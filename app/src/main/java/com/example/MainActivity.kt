package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.DeviceAuthResult
import com.example.auth.DeviceLockAuthManager
import com.example.auth.DeviceRegistrationStore
import com.example.auth.DeviceSecurityStatus
import com.example.auth.GoogleAuthHelper
import com.example.auth.RegisteredDeviceRecord
import com.example.auth.findFragmentActivity
import com.example.data.AccountStatus
import com.example.data.AppPreferencesStore
import com.example.data.CircleFundFinanceRepository
import com.example.data.CircleFundRepository
import com.example.data.ContributionStatus
import com.example.data.MemberRole
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.LoadingStateCard
import com.example.ui.components.WorkspaceErrorRecoveryCard
import com.example.ui.screens.AdminClaimRequiredScreen
import com.example.ui.screens.AuditLogsScreen
import com.example.ui.screens.ChatAndNoticesScreen
import com.example.ui.screens.ContributionsScreen
import com.example.ui.screens.DevFundScreen
import com.example.ui.screens.DeviceLockGateScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MembersScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.NoDeviceLockScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingGateScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.RestoreCloudIdentityScreen
import com.example.ui.screens.RoundsScreen
import com.example.ui.screens.RulesAndVotingScreen
import com.example.ui.screens.SettingsAndDistributionScreen
import com.example.ui.screens.SignaturesQueueScreen
import com.example.ui.screens.WorkspaceBootstrapScreen
import com.example.ui.screens.WorkspaceSetupOrJoinScreen
import com.example.ui.theme.CircleFundTheme
import com.example.viewmodel.CircleFundViewModel
import com.example.viewmodel.PendingAdminInitParams
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private const val DEFAULT_DISTRIBUTION_URL =
    "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"

private const val ADMIN_EMAIL = "deeppulsejohn@gmail.com"

private enum class MainTab(val icon: ImageVector) {
    HOME(Icons.Default.Home),
    ROUNDS(Icons.Default.Loop),
    CONTRIBUTIONS(Icons.AutoMirrored.Filled.ReceiptLong),
    MEMBERS(Icons.Default.Group),
    MORE(Icons.Default.Apps)
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CircleFundRootApp()
        }
    }
}

@Composable
private fun CircleFundRootApp() {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { AppPreferencesStore(context.applicationContext) }
    val deviceRegStore = remember(context) { DeviceRegistrationStore(context.applicationContext) }
    val baseRepo = remember(context) { CircleFundRepository(context.applicationContext) }
    val financeRepo = remember(baseRepo) { CircleFundFinanceRepository(baseRepo) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }

    val language by prefs.languageFlow.collectAsStateWithLifecycle(AppLanguage.EN)

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var isRegStoreLoaded by remember { mutableStateOf(false) }
    var registeredDevice by remember { mutableStateOf<RegisteredDeviceRecord?>(null) }
    var autoSignInChecked by remember { mutableStateOf(auth.currentUser != null) }

    var deviceSecurityStatus by remember {
        mutableStateOf(DeviceLockAuthManager.checkDeviceSecurity(context))
    }
    // Single clean in-memory lock flag: false on cold app launch / process start,
    // true after native Pattern/PIN/Password authentication succeeds, and stays true
    // across all navigation, refreshes, and Firebase operations until the user explicitly locks or closes the app.
    var isAppUnlocked by remember { mutableStateOf(false) }
    var isDevicePromptActive by remember { mutableStateOf(false) }
    var hasAutoPromptedForCurrentLock by remember { mutableStateOf(false) }
    var deviceLockError by remember { mutableStateOf<String?>(null) }
    var showManualLockNotice by remember { mutableStateOf(false) }

    var isAuthOrSetupBusy by remember { mutableStateOf(false) }
    var isInteractiveSetupInFlight by remember { mutableStateOf(false) }
    var pendingAdminInitParams by remember { mutableStateOf<PendingAdminInitParams?>(null) }
    var setupError by remember { mutableStateOf<String?>(null) }

    val keyguardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isDevicePromptActive = false
        if (result.resultCode == Activity.RESULT_OK) {
            isAppUnlocked = true
            deviceLockError = null
            showManualLockNotice = false
        } else {
            deviceLockError = "Device lock confirmation was cancelled or failed. Unlock to continue."
        }
    }

    fun invokeNativeDeviceLock() {
        val host = activity
        if (host == null) {
            deviceLockError = "Unable to launch system device lock from current window."
            return
        }
        val status = DeviceLockAuthManager.checkDeviceSecurity(host)
        deviceSecurityStatus = status
        if (status == DeviceSecurityStatus.NoScreenLockConfigured) {
            isAppUnlocked = false
            return
        }
        isDevicePromptActive = true
        deviceLockError = null
        DeviceLockAuthManager.authenticateWithDeviceLock(
            activity = host,
            title = "Unlock CIRCLE FUND",
            subtitle = "Confirm your phone's screen lock",
            description = "Use your device Pattern, PIN, or Password to open CIRCLE FUND.",
            keyguardLauncher = keyguardLauncher
        ) { authResult ->
            isDevicePromptActive = false
            when (authResult) {
                DeviceAuthResult.Authenticated -> {
                    isAppUnlocked = true
                    deviceLockError = null
                    showManualLockNotice = false
                }
                DeviceAuthResult.NoScreenLock -> {
                    isAppUnlocked = false
                    deviceSecurityStatus = DeviceSecurityStatus.NoScreenLockConfigured
                }
                is DeviceAuthResult.CancelledOrFailed -> {
                    deviceLockError = authResult.message
                }
            }
        }
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val rootLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(rootLifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val refreshed = DeviceLockAuthManager.checkDeviceSecurity(context)
                deviceSecurityStatus = refreshed
                if (refreshed == DeviceSecurityStatus.NoScreenLockConfigured) {
                    isAppUnlocked = false
                }
            }
        }
        rootLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { rootLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        registeredDevice = deviceRegStore.readRegistration()
        deviceSecurityStatus = DeviceLockAuthManager.checkDeviceSecurity(context)
        isRegStoreLoaded = true
    }

    LaunchedEffect(
        isRegStoreLoaded,
        deviceSecurityStatus,
        isAppUnlocked,
        isDevicePromptActive,
        hasAutoPromptedForCurrentLock
    ) {
        if (isRegStoreLoaded &&
            deviceSecurityStatus == DeviceSecurityStatus.Ready &&
            !isAppUnlocked &&
            !isDevicePromptActive &&
            !hasAutoPromptedForCurrentLock
        ) {
            hasAutoPromptedForCurrentLock = true
            invokeNativeDeviceLock()
        }
    }

    LaunchedEffect(isAppUnlocked) {
        if (isAppUnlocked && !autoSignInChecked) {
            if (auth.currentUser == null && activity != null) {
                GoogleAuthHelper.attemptAutoSignIn(activity, credentialManager, auth)
            }
            autoSignInChecked = true
        }
    }

    suspend fun performUnlinkAndSignOut(beforeSignOut: (suspend () -> Unit)? = null) {
        beforeSignOut?.invoke()
        deviceRegStore.clearRegistration()
        registeredDevice = null
        pendingAdminInitParams = null
        isInteractiveSetupInFlight = false
        setupError = null
        deviceLockError = null
        showManualLockNotice = false
        isAppUnlocked = false
        hasAutoPromptedForCurrentLock = false
        GoogleAuthHelper.signOut(credentialManager, auth)
    }

    CircleFundTheme {
        CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
            when {
                !isRegStoreLoaded -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingStateCard("Preparing Circle Fund...")
                    }
                }

                deviceSecurityStatus == DeviceSecurityStatus.NoScreenLockConfigured -> {
                    NoDeviceLockScreen(
                        onOpenSecuritySettings = {
                            DeviceLockAuthManager.openDeviceLockSettings(context)
                        },
                        onRecheckDeviceLock = {
                            val status = DeviceLockAuthManager.checkDeviceSecurity(context)
                            deviceSecurityStatus = status
                            if (status == DeviceSecurityStatus.Ready) {
                                hasAutoPromptedForCurrentLock = false
                                invokeNativeDeviceLock()
                            }
                        }
                    )
                }

                !isAppUnlocked -> {
                    DeviceLockGateScreen(
                        language = language,
                        errorMessage = deviceLockError,
                        sessionExpiredNotice = showManualLockNotice,
                        isPromptActive = isDevicePromptActive,
                        hasRegisteredDevice = registeredDevice != null,
                        onToggleLanguage = { lang -> scope.launch { prefs.setLanguage(lang) } },
                        onRequestDeviceUnlock = { invokeNativeDeviceLock() },
                        onUnlinkDevice = if (registeredDevice != null) {
                            { scope.launch { performUnlinkAndSignOut() } }
                        } else null
                    )
                }

                !autoSignInChecked && currentUser == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingStateCard("Verifying workspace session...")
                    }
                }

                (currentUser == null || isInteractiveSetupInFlight) && registeredDevice != null -> {
                    val savedReg = registeredDevice!!
                    RestoreCloudIdentityScreen(
                        emailHint = if (savedReg.role == MemberRole.OWNER_ADMIN.name) ADMIN_EMAIL else "",
                        isBusy = isAuthOrSetupBusy,
                        errorMessage = setupError,
                        onRestoreGoogleSession = {
                            if (activity != null) {
                                scope.launch {
                                    isInteractiveSetupInFlight = true
                                    isAuthOrSetupBusy = true
                                    setupError = null
                                    try {
                                        val res = GoogleAuthHelper.signInWithGoogle(activity, credentialManager, auth)
                                        res.onSuccess { firebaseUser ->
                                            if (firebaseUser.uid != savedReg.authUid && savedReg.role != MemberRole.OWNER_ADMIN.name) {
                                                setupError = "Signed-in account does not match this device's registered member. Unlink device first if switching members."
                                                GoogleAuthHelper.signOut(credentialManager, auth)
                                            }
                                        }.onFailure { err ->
                                            setupError = err.localizedMessage ?: "Failed to reconnect Firebase workspace identity."
                                        }
                                    } finally {
                                        isAuthOrSetupBusy = false
                                        isInteractiveSetupInFlight = false
                                    }
                                }
                            }
                        },
                        onUnlinkDevice = {
                            scope.launch { performUnlinkAndSignOut() }
                        }
                    )
                }

                currentUser == null || isInteractiveSetupInFlight -> {
                    WorkspaceSetupOrJoinScreen(
                        language = language,
                        isBusy = isAuthOrSetupBusy,
                        errorMessage = setupError,
                        onToggleLanguage = { lang -> scope.launch { prefs.setLanguage(lang) } },
                        onAdminInitialize = { groupName, tagline, adminPhone ->
                            if (activity != null) {
                                scope.launch {
                                    isInteractiveSetupInFlight = true
                                    isAuthOrSetupBusy = true
                                    setupError = null
                                    try {
                                        val signInRes = GoogleAuthHelper.signInWithGoogle(activity, credentialManager, auth)
                                        signInRes.onSuccess { firebaseUser ->
                                            val isOfficialEmail = firebaseUser.isEmailVerified &&
                                                firebaseUser.email.equals(ADMIN_EMAIL, ignoreCase = true)
                                            val hasClaim = baseRepo.hasTrustedOwnerAdminClaim(forceRefresh = !isOfficialEmail)
                                            if (!hasClaim && !isOfficialEmail) {
                                                setupError = "Only BEATUS JOHN's authorized account ($ADMIN_EMAIL) can initialize or manage Admin access."
                                                GoogleAuthHelper.signOut(credentialManager, auth)
                                            } else {
                                                // Hand off initialization to CircleFundViewModel so Firestore bootstrap executes once without racing.
                                                pendingAdminInitParams = PendingAdminInitParams(
                                                    uid = firebaseUser.uid,
                                                    groupName = groupName,
                                                    tagline = tagline,
                                                    adminPhone = adminPhone
                                                )
                                            }
                                        }.onFailure { err ->
                                            setupError = err.localizedMessage ?: "Authorization cancelled."
                                        }
                                    } finally {
                                        isAuthOrSetupBusy = false
                                        isInteractiveSetupInFlight = false
                                    }
                                }
                            }
                        },
                        onMemberJoinWithInvite = { fullName, username, phone, inviteCode ->
                            if (activity != null) {
                                scope.launch {
                                    isInteractiveSetupInFlight = true
                                    isAuthOrSetupBusy = true
                                    setupError = null
                                    try {
                                        val signInRes = GoogleAuthHelper.signInWithGoogle(activity, credentialManager, auth)
                                        signInRes.onSuccess { firebaseUser ->
                                            val hasClaim = baseRepo.hasTrustedOwnerAdminClaim(forceRefresh = false)
                                            val isOfficialEmail = firebaseUser.isEmailVerified &&
                                                firebaseUser.email.equals(ADMIN_EMAIL, ignoreCase = true)
                                            if (hasClaim || isOfficialEmail) {
                                                setupError = "BEATUS JOHN is OWNER + ADMIN. Please use the Initialize Group tab."
                                                GoogleAuthHelper.signOut(credentialManager, auth)
                                            } else {
                                                val joinRes = baseRepo.submitJoinOrClaimRequest(
                                                    fullName = fullName,
                                                    username = username,
                                                    phoneNumber = phone,
                                                    inviteCodeInput = inviteCode
                                                )
                                                joinRes.onSuccess {
                                                    val reg = RegisteredDeviceRecord(
                                                        authUid = firebaseUser.uid,
                                                        memberId = "pending_${firebaseUser.uid}",
                                                        workspaceId = "circle_fund",
                                                        role = MemberRole.MEMBER.name
                                                    )
                                                    deviceRegStore.saveRegistration(reg)
                                                    registeredDevice = reg
                                                }.onFailure { err ->
                                                    setupError = err.localizedMessage ?: "Could not verify invite code."
                                                    GoogleAuthHelper.signOut(credentialManager, auth)
                                                }
                                            }
                                        }.onFailure { err ->
                                            setupError = err.localizedMessage ?: "Device linking cancelled."
                                        }
                                    } finally {
                                        isAuthOrSetupBusy = false
                                        isInteractiveSetupInFlight = false
                                    }
                                }
                            }
                        },
                        onExistingUserSignIn = {
                            if (activity != null) {
                                scope.launch {
                                    isInteractiveSetupInFlight = true
                                    isAuthOrSetupBusy = true
                                    setupError = null
                                    try {
                                        val signInRes = GoogleAuthHelper.signInWithGoogle(activity, credentialManager, auth)
                                        signInRes.onFailure { err ->
                                            setupError = err.localizedMessage ?: "Google sign-in cancelled."
                                        }
                                    } finally {
                                        isAuthOrSetupBusy = false
                                        isInteractiveSetupInFlight = false
                                    }
                                }
                            }
                        }
                    )
                }

                else -> {
                    val user = currentUser!!
                    key(user.uid) {
                        val isOfficialAdminEmail = user.isEmailVerified &&
                            user.email.equals(ADMIN_EMAIL, ignoreCase = true)

                        val vm: CircleFundViewModel = viewModel(
                            key = user.uid,
                            factory = CircleFundViewModel.Factory(
                                baseRepo = baseRepo,
                                financeRepo = financeRepo,
                                prefs = prefs,
                                uid = user.uid,
                                email = user.email ?: "",
                                isOfficialAdminEmail = isOfficialAdminEmail,
                                distributionUrl = DEFAULT_DISTRIBUTION_URL,
                                initialPendingAdminInit = pendingAdminInitParams?.takeIf { it.uid == user.uid },
                                onPendingAdminInitConsumed = { pendingAdminInitParams = null },
                                onInitialAdminInitialized = { initUid ->
                                    scope.launch {
                                        val reg = RegisteredDeviceRecord(
                                            authUid = initUid,
                                            memberId = "member_beatus_john",
                                            workspaceId = "circle_fund",
                                            role = MemberRole.OWNER_ADMIN.name
                                        )
                                        deviceRegStore.saveRegistration(reg)
                                        registeredDevice = reg
                                    }
                                }
                            )
                        )

                        LaunchedEffect(isAppUnlocked) {
                            vm.setDeviceUnlockedForSync(isAppUnlocked)
                        }

                        AuthenticatedCircleFundContent(
                            vm = vm,
                            isOfficialAdminEmail = isOfficialAdminEmail,
                            registeredDevice = registeredDevice,
                            onSaveDeviceRegistration = { rec ->
                                scope.launch {
                                    deviceRegStore.saveRegistration(rec)
                                    registeredDevice = rec
                                }
                            },
                            onLockDevice = {
                                showManualLockNotice = true
                                isAppUnlocked = false
                                hasAutoPromptedForCurrentLock = false
                            },
                            onSignOutWithCleanup = { beforeSignOut ->
                                scope.launch {
                                    performUnlinkAndSignOut(beforeSignOut)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedCircleFundContent(
    vm: CircleFundViewModel,
    isOfficialAdminEmail: Boolean,
    registeredDevice: RegisteredDeviceRecord?,
    onSaveDeviceRegistration: (RegisteredDeviceRecord) -> Unit,
    onLockDevice: () -> Unit,
    onSignOutWithCleanup: (beforeSignOut: suspend () -> Unit) -> Unit
) {
    val strings = LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    val handleSignOut: () -> Unit = {
        onSignOutWithCleanup { vm.prepareLogout() }
    }

    val isAuthTokenReady by vm.isAuthTokenReady.collectAsStateWithLifecycle()
    val authTokenError by vm.authTokenError.collectAsStateWithLifecycle()
    val hasTrustedAdminClaim by vm.hasTrustedAdminClaim.collectAsStateWithLifecycle()
    val isEmptyBootstrapEligible by vm.isEmptyWorkspaceBootstrapEligible.collectAsStateWithLifecycle()
    val bootstrapError by vm.bootstrapError.collectAsStateWithLifecycle()
    val workspaceInitError by vm.workspaceInitError.collectAsStateWithLifecycle()
    val memberLinkState by vm.memberLinkState.collectAsStateWithLifecycle()
    val ownJoinState by vm.ownJoinRequestState.collectAsStateWithLifecycle()
    val groupMetaState by vm.groupMetaState.collectAsStateWithLifecycle()
    val membersState by vm.membersState.collectAsStateWithLifecycle()
    val cyclesState by vm.cyclesState.collectAsStateWithLifecycle()
    val roundsState by vm.roundsState.collectAsStateWithLifecycle()
    val contributionsState by vm.contributionsState.collectAsStateWithLifecycle()
    val expensesState by vm.devFundExpensesState.collectAsStateWithLifecycle()
    val notificationsState by vm.notificationsState.collectAsStateWithLifecycle()
    val auditLogsState by vm.auditLogsState.collectAsStateWithLifecycle()
    val pendingJoinState by vm.pendingJoinRequestsState.collectAsStateWithLifecycle()
    val language by vm.languageState.collectAsStateWithLifecycle()
    val deviceAlertsEnabled by vm.deviceAlertsEnabledState.collectAsStateWithLifecycle()
    val isSessionLoaded by vm.isSessionLoaded.collectAsStateWithLifecycle()
    val hasSigningPin by vm.hasSigningPin.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val isWorkspaceInitInProgress by vm.isWorkspaceInitInProgress.collectAsStateWithLifecycle()

    LaunchedEffect(vm) {
        vm.feedback.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val link = (memberLinkState as? UiState.Success)?.data
    val joinReq = (ownJoinState as? UiState.Success)?.data
    val groupMeta = (groupMetaState as? UiState.Success)?.data
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val rounds = (roundsState as? UiState.Success)?.data.orEmpty()
    val contributions = (contributionsState as? UiState.Success)?.data.orEmpty()

    val hasActiveAdminLink = link != null &&
        link.status == AccountStatus.ACTIVE.name &&
        MemberRole.safe(link.role).isAdminPrivilege()
    val isBoundWorkspaceOwner = isOfficialAdminEmail &&
        groupMeta != null &&
        groupMeta.adminUid == vm.currentUserId
    val isAuthorizedAdmin = (hasTrustedAdminClaim == true) || hasActiveAdminLink || isBoundWorkspaceOwner

    LaunchedEffect(
        hasTrustedAdminClaim,
        isBoundWorkspaceOwner,
        isEmptyBootstrapEligible,
        bootstrapError,
        groupMeta,
        link,
        isBusy,
        isWorkspaceInitInProgress,
        memberLinkState,
        groupMetaState
    ) {
        if (isBusy || isWorkspaceInitInProgress || bootstrapError != null || memberLinkState is UiState.Loading ||
            memberLinkState is UiState.Error || groupMetaState is UiState.Loading || groupMetaState is UiState.Error
        ) {
            return@LaunchedEffect
        }
        val shouldSyncExisting = (hasTrustedAdminClaim == true || isBoundWorkspaceOwner) &&
            isEmptyBootstrapEligible == false &&
            (link == null ||
                link.role != MemberRole.OWNER_ADMIN.name ||
                link.status != AccountStatus.ACTIVE.name ||
                groupMeta == null ||
                vm.currentUserId !in groupMeta.memberUids)
        if (shouldSyncExisting) {
            vm.ensureOwnerAdminLinked()
        }
    }

    LaunchedEffect(registeredDevice, isAuthorizedAdmin, link, groupMeta) {
        if (registeredDevice == null) {
            if (isAuthorizedAdmin && groupMeta != null && link != null && link.status == AccountStatus.ACTIVE.name) {
                onSaveDeviceRegistration(
                    RegisteredDeviceRecord(
                        authUid = vm.currentUserId,
                        memberId = link.memberId.ifBlank { "member_beatus_john" },
                        workspaceId = "circle_fund",
                        role = MemberRole.OWNER_ADMIN.name
                    )
                )
            } else if (!isAuthorizedAdmin && link != null && link.status == AccountStatus.ACTIVE.name) {
                onSaveDeviceRegistration(
                    RegisteredDeviceRecord(
                        authUid = vm.currentUserId,
                        memberId = link.memberId,
                        workspaceId = "circle_fund",
                        role = link.role
                    )
                )
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !isSessionLoaded ||
                    isAuthTokenReady == null ||
                    memberLinkState is UiState.Loading ||
                    groupMetaState is UiState.Loading ||
                    hasTrustedAdminClaim == null ||
                    isEmptyBootstrapEligible == null -> {
                    LoadingStateCard("Syncing Circle Fund workspace & permissions...")
                }

                authTokenError != null || isAuthTokenReady == false -> {
                    WorkspaceErrorRecoveryCard(
                        title = "Session Verification Failed",
                        message = "Device lock passed, but CIRCLE FUND could not verify a valid Firebase authentication token. Tap Retry Sync or Unlink Device to sign in again.",
                        detail = authTokenError,
                        onRetry = { vm.retryWorkspaceSync() },
                        onSignOut = handleSignOut,
                        testTagPrefix = "auth_token_error"
                    )
                }

                bootstrapError != null -> {
                    val bErr = bootstrapError!!
                    WorkspaceErrorRecoveryCard(
                        title = bErr.userTitle,
                        message = bErr.userMessage,
                        detail = bErr.detailSummary(),
                        onRetry = { vm.retryWorkspaceSync() },
                        onSignOut = handleSignOut,
                        testTagPrefix = "bootstrap_error"
                    )
                }

                memberLinkState is UiState.Error || groupMetaState is UiState.Error -> {
                    val errState = (memberLinkState as? UiState.Error)
                        ?: (groupMetaState as? UiState.Error)
                    val classified = errState?.classified
                    WorkspaceErrorRecoveryCard(
                        title = classified?.userTitle ?: "Workspace Access Error",
                        message = classified?.userMessage
                            ?: "Your device is unlocked, but Firestore rejected reading your membership or workspace metadata. Confirm your signed-in account is approved or tap Retry Sync.",
                        detail = classified?.detailSummary() ?: errState?.message,
                        onRetry = { vm.retryWorkspaceSync() },
                        onSignOut = handleSignOut,
                        testTagPrefix = "workspace_sync_error"
                    )
                }

                isWorkspaceInitInProgress ||
                    ((isOfficialAdminEmail || hasTrustedAdminClaim == true) && isEmptyBootstrapEligible == true && (groupMeta == null || workspaceInitError != null)) -> {
                    WorkspaceBootstrapScreen(
                        email = vm.currentUserEmail,
                        isBusy = isBusy || isWorkspaceInitInProgress,
                        existingWorkspaceDetected = groupMeta != null,
                        memberCount = members.size,
                        roundCount = rounds.size,
                        contributionCount = contributions.size,
                        errorTitle = workspaceInitError?.userTitle,
                        errorDetail = workspaceInitError?.let { "${it.userMessage}\n\n${it.detailSummary()}" },
                        onInitialize = { groupName, tagline, adminPhone ->
                            vm.initializeWorkspace(groupName, tagline, adminPhone) {
                                onSaveDeviceRegistration(
                                    RegisteredDeviceRecord(
                                        authUid = vm.currentUserId,
                                        memberId = "member_beatus_john",
                                        workspaceId = "circle_fund",
                                        role = MemberRole.OWNER_ADMIN.name
                                    )
                                )
                            }
                        },
                        onSignOut = handleSignOut
                    )
                }

                isOfficialAdminEmail && !isAuthorizedAdmin -> {
                    AdminClaimRequiredScreen(
                        email = vm.currentUserEmail,
                        isBusy = isBusy,
                        onRetryCheck = { vm.retryWorkspaceSync() },
                        onSignOut = handleSignOut
                    )
                }

                isAuthorizedAdmin && groupMeta != null && link == null -> {
                    LoadingStateCard("Restoring BEATUS JOHN OWNER + ADMIN profile...")
                }

                isAuthorizedAdmin && groupMeta == null && isEmptyBootstrapEligible == false -> {
                    LoadingStateCard("Syncing BEATUS JOHN OWNER + ADMIN workspace...")
                }

                isAuthorizedAdmin && groupMeta == null -> {
                    WorkspaceBootstrapScreen(
                        email = vm.currentUserEmail,
                        isBusy = isBusy,
                        existingWorkspaceDetected = false,
                        memberCount = members.size,
                        roundCount = rounds.size,
                        contributionCount = contributions.size,
                        errorTitle = workspaceInitError?.userTitle,
                        errorDetail = workspaceInitError?.let { "${it.userMessage}\n\n${it.detailSummary()}" },
                        onInitialize = { groupName, tagline, adminPhone ->
                            vm.initializeWorkspace(groupName, tagline, adminPhone) {
                                onSaveDeviceRegistration(
                                    RegisteredDeviceRecord(
                                        authUid = vm.currentUserId,
                                        memberId = "member_beatus_john",
                                        workspaceId = "circle_fund",
                                        role = MemberRole.OWNER_ADMIN.name
                                    )
                                )
                            }
                        },
                        onSignOut = handleSignOut
                    )
                }

                !isAuthorizedAdmin && (link == null || link.status != AccountStatus.ACTIVE.name) -> {
                    OnboardingGateScreen(
                        email = vm.currentUserEmail,
                        memberLink = link,
                        ownJoinRequest = joinReq,
                        isBusy = isBusy,
                        onSubmitRequest = { fullName, username, phone, inviteCode ->
                            vm.submitJoinOrClaim(fullName, username, phone, inviteCode)
                            onSaveDeviceRegistration(
                                RegisteredDeviceRecord(
                                    authUid = vm.currentUserId,
                                    memberId = "pending_${vm.currentUserId}",
                                    workspaceId = "circle_fund",
                                    role = MemberRole.MEMBER.name
                                )
                            )
                        },
                        onRetryCheck = { vm.retryWorkspaceSync() },
                        onSignOut = handleSignOut
                    )
                }

                else -> {
                    val resolvedLink = link ?: return@Box
                    val cycles = (cyclesState as? UiState.Success)?.data.orEmpty()
                    val expenses = (expensesState as? UiState.Success)?.data.orEmpty()
                    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
                    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
                    val pendingRequests = (pendingJoinState as? UiState.Success)?.data.orEmpty()

                    val isAdmin = isAuthorizedAdmin || MemberRole.safe(resolvedLink.role).isAdminPrivilege()
                    val currentMember = members.firstOrNull { it.id == resolvedLink.memberId || it.authUid == vm.currentUserId }
                    val actorName = currentMember?.fullName ?: resolvedLink.username
                    val allMemberUids = groupMeta?.memberUids?.ifEmpty { listOf(vm.currentUserId) } ?: listOf(vm.currentUserId)
                    val activeCycleId = groupMeta?.activeCycleId ?: cycles.lastOrNull()?.id ?: "cycle_1"

                    LaunchedEffect(isAdmin, activeCycleId, rounds, members) {
                        vm.syncRound4IfNeeded(isAdmin, activeCycleId, rounds, members)
                    }

                    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
                    var moreSubRoute by rememberSaveable { mutableStateOf<String?>(null) }
                    var openAddMemberDialog by remember { mutableStateOf(false) }
                    var openCreateContribDialog by remember { mutableStateOf(false) }

                    BackHandler(enabled = currentTab == MainTab.MORE && moreSubRoute != null) {
                        moreSubRoute = null
                    }
                    BackHandler(enabled = currentTab != MainTab.HOME && moreSubRoute == null) {
                        currentTab = MainTab.HOME
                    }

                    val pendingSigCount = contributions.count { c ->
                        (c.status == ContributionStatus.PENDING_SIGNATURE.name && c.contributorUid == vm.currentUserId) ||
                            (isAdmin && (c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || c.status == ContributionStatus.DISPUTED.name)) ||
                            (c.status == ContributionStatus.ADMIN_VERIFIED.name && (c.recipientUid == vm.currentUserId || (c.recipientMemberId == "group_dev_fund" && isAdmin)))
                    }
                    val unreadNotifCount = notifications.count { vm.currentUserId !in it.readByUids }

                    fun tabLabel(tab: MainTab): String = when (tab) {
                        MainTab.HOME -> strings.navHome
                        MainTab.ROUNDS -> strings.navRounds
                        MainTab.CONTRIBUTIONS -> strings.navContributions
                        MainTab.MEMBERS -> strings.navMembers
                        MainTab.MORE -> strings.navMore
                    }

                    fun lockNow() {
                        vm.lockWorkspace()
                        onLockDevice()
                    }

                    val screenContent: @Composable () -> Unit = {
                        val firstCoreErrorState = listOf(
                            membersState, cyclesState, roundsState, contributionsState
                        ).filterIsInstance<UiState.Error>().firstOrNull()

                        val isCoreStillLoading = membersState is UiState.Loading && members.isEmpty()

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 840.dp)
                                    .fillMaxSize()
                            ) {
                                when {
                                    firstCoreErrorState != null && members.isEmpty() -> {
                                        val coreClassified = firstCoreErrorState.classified
                                        WorkspaceErrorRecoveryCard(
                                            title = coreClassified?.userTitle ?: "Group Ledger Sync Error",
                                            message = coreClassified?.userMessage
                                                ?: "Your device is unlocked, but Firestore could not load the shared ledger. Check that your account is active in member_links & group_meta, or tap Retry Sync.",
                                            detail = coreClassified?.detailSummary() ?: firstCoreErrorState.message,
                                            onRetry = { vm.retryWorkspaceSync() },
                                            onSignOut = handleSignOut,
                                            testTagPrefix = "ledger_error"
                                        )
                                    }

                                    isCoreStillLoading -> {
                                        LoadingStateCard("Loading Circle Fund ledger...")
                                    }

                                    else -> Column(modifier = Modifier.fillMaxSize()) {
                                        if (firstCoreErrorState != null) {
                                            val warnClassified = firstCoreErrorState.classified
                                            Surface(
                                                color = com.example.ui.theme.GoldSoftContainer,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    .testTag("offline_sync_banner")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = warnClassified?.userTitle ?: "Offline / Sync Paused",
                                                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                            color = com.example.ui.theme.GoldOnContainer
                                                        )
                                                        Text(
                                                            text = "Showing cached records. ${warnClassified?.userMessage ?: firstCoreErrorState.message}",
                                                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                            color = com.example.ui.theme.GoldOnContainer,
                                                            maxLines = 2
                                                        )
                                                    }
                                                    TextButton(onClick = { vm.retryWorkspaceSync() }) {
                                                        Text("Retry")
                                                    }
                                                }
                                            }
                                        }
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when (currentTab) {
                                        MainTab.HOME -> HomeDashboardScreen(
                                            currentUid = vm.currentUserId,
                                            currentMember = currentMember,
                                            isAdmin = isAdmin,
                                            groupMeta = groupMeta,
                                            members = members,
                                            cycles = cycles,
                                            rounds = rounds,
                                            contributions = contributions,
                                            expenses = expenses,
                                            auditLogs = auditLogs,
                                            notifications = notifications,
                                            pendingJoinRequests = pendingRequests,
                                            onNavigateToRounds = { currentTab = MainTab.ROUNDS },
                                            onNavigateToContributions = { openDialog ->
                                                currentTab = MainTab.CONTRIBUTIONS
                                                openCreateContribDialog = openDialog
                                            },
                                            onNavigateToMembers = { openDialog ->
                                                currentTab = MainTab.MEMBERS
                                                openAddMemberDialog = openDialog
                                            },
                                            onNavigateToMoreDestination = { route ->
                                                currentTab = MainTab.MORE
                                                moreSubRoute = route
                                            },
                                            onLockWorkspace = { lockNow() }
                                        )

                                        MainTab.ROUNDS -> RoundsScreen(
                                            isAdmin = isAdmin,
                                            currentMember = currentMember,
                                            members = members,
                                            cycles = cycles,
                                            rounds = rounds,
                                            contributions = contributions,
                                            activeCycleId = activeCycleId,
                                            allMemberUids = allMemberUids,
                                            onCreateRound = { cId, num, name, type, recipient, target, perMember, notes ->
                                                vm.createRound(cId, num, name, type, recipient, target, perMember, notes, allMemberUids)
                                            },
                                            onUpdateRound = { r, target, status, notes ->
                                                vm.updateRoundConfig(r, target, status, notes)
                                            },
                                            onToggleReadiness = { cycle, mId -> vm.toggleCycleReadiness(cycle, mId) },
                                            onCloseCycle = { cycle -> vm.closeAndArchiveCycle(cycle, allMemberUids) },
                                            onOpenNewCycle = { num, title, perM, devM ->
                                                vm.openNewCycle(num, title, perM, devM, members, allMemberUids)
                                            }
                                        )

                                        MainTab.CONTRIBUTIONS -> {
                                            val contribCorrectionsState by vm.correctionsState.collectAsStateWithLifecycle()
                                            val contribCorrections = (contribCorrectionsState as? UiState.Success)?.data.orEmpty()
                                            ContributionsScreen(
                                            currentUid = vm.currentUserId,
                                            currentMember = currentMember,
                                            isAdmin = isAdmin,
                                            hasSigningPin = hasSigningPin,
                                            members = members,
                                            rounds = rounds,
                                            contributions = contributions,
                                            corrections = contribCorrections,
                                            openCreateDialogInitially = openCreateContribDialog,
                                            onConsumeOpenCreateDialog = { openCreateContribDialog = false },
                                            onVerifyPin = { pin -> vm.verifySigningPin(pin) },
                                            onCreateContribution = { r, contribMember, amount, method, note, ev ->
                                                vm.createContribution(r, contribMember, amount, method, note, ev, actorName, allMemberUids)
                                            },
                                            onSignContribution = { c, stmt, strokes, ev ->
                                                vm.signContribution(c, stmt, strokes, ev)
                                            },
                                            onVerifyOrReject = { c, approve, reason ->
                                                vm.verifyOrRejectContribution(c, approve, actorName, reason)
                                            },
                                            onConfirmReceipt = { c, round, stmt ->
                                                vm.confirmRecipientReceipt(c, round, stmt, actorName)
                                            },
                                            onDispute = { c, reason -> vm.disputeContribution(c, actorName, reason) },
                                            onCreateCorrection = { orig, newAmt, reason ->
                                                vm.createLinkedCorrection(orig, newAmt, reason, actorName)
                                            }
                                        )
                                        }

                                        MainTab.MEMBERS -> MembersScreen(
                                            currentUid = vm.currentUserId,
                                            isAdmin = isAdmin,
                                            members = members,
                                            contributions = contributions,
                                            pendingJoinRequests = pendingRequests,
                                            openAddDialogInitially = openAddMemberDialog,
                                            onConsumeOpenAddDialog = { openAddMemberDialog = false },
                                            onAddMember = { fn, un, ph, role, st, img ->
                                                vm.addMember(fn, un, ph, role, st, img)
                                            },
                                            onApproveRequest = { req -> vm.approveJoinRequest(req) },
                                            onRejectRequest = { req -> vm.rejectJoinRequest(req) },
                                            onApproveMemberDirect = { m -> vm.approvePendingMemberDirect(m) },
                                            onUpdateMemberByAdmin = { m, fn, ph, st, img ->
                                                vm.updateMemberByAdmin(m, fn, ph, st, img)
                                            },
                                            onUpdateOwnProfile = { m, ph, img -> vm.updateOwnProfile(m, ph, img) },
                                            onIssueResetInvite = { m -> vm.issueResetInvite(m) }
                                        )

                                        MainTab.MORE -> when (moreSubRoute) {
                                            "rules" -> {
                                                val rulesDocsState by vm.rulesState.collectAsStateWithLifecycle()
                                                val votesListState by vm.votesState.collectAsStateWithLifecycle()
                                                val rulesDocs = (rulesDocsState as? UiState.Success)?.data.orEmpty()
                                                val votes = (votesListState as? UiState.Success)?.data.orEmpty()
                                                RulesAndVotingScreen(
                                                currentUid = vm.currentUserId,
                                                isAdmin = isAdmin,
                                                language = language,
                                                members = members,
                                                rulesDocs = rulesDocs,
                                                votes = votes,
                                                onBack = { moreSubRoute = null },
                                                onAcknowledgeRules = { doc -> vm.acknowledgeRules(doc, actorName) },
                                                onPublishNewRules = { ver, title, en, sw ->
                                                    vm.publishNewRulesVersion(ver, title, en, sw, allMemberUids)
                                                },
                                                onCreateVote = { title, desc, cat ->
                                                    vm.createVote(title, desc, cat, actorName, allMemberUids)
                                                },
                                                onCastVote = { vote, choice -> vm.castVote(vote, choice) },
                                                onFinalizeVote = { vote, status -> vm.finalizeVote(vote, status, actorName) }
                                            )
                                            }

                                            "signatures" -> SignaturesQueueScreen(
                                                currentUid = vm.currentUserId,
                                                isAdmin = isAdmin,
                                                hasSigningPin = hasSigningPin,
                                                rounds = rounds,
                                                contributions = contributions,
                                                onVerifyPin = { pin -> vm.verifySigningPin(pin) },
                                                onSignContribution = { c, stmt, strokes, ev ->
                                                    vm.signContribution(c, stmt, strokes, ev)
                                                },
                                                onVerifyOrReject = { c, approve, reason ->
                                                    vm.verifyOrRejectContribution(c, approve, actorName, reason)
                                                },
                                                onConfirmReceipt = { c, round, stmt ->
                                                    vm.confirmRecipientReceipt(c, round, stmt, actorName)
                                                },
                                                onBack = { moreSubRoute = null }
                                            )

                                            "reports" -> ReportsScreen(
                                                groupMeta = groupMeta,
                                                members = members,
                                                cycles = cycles,
                                                rounds = rounds,
                                                contributions = contributions,
                                                expenses = expenses,
                                                auditLogs = auditLogs,
                                                onBack = { moreSubRoute = null }
                                            )

                                            "dev_fund" -> DevFundScreen(
                                                currentUid = vm.currentUserId,
                                                isAdmin = isAdmin,
                                                activeCycleId = activeCycleId,
                                                members = members,
                                                rounds = rounds,
                                                contributions = contributions,
                                                expenses = expenses,
                                                onBack = { moreSubRoute = null },
                                                onCreateExpense = { cId, amt, desc, reason, ev ->
                                                    vm.createDevFundExpense(cId, amt, desc, reason, ev, actorName, allMemberUids)
                                                },
                                                onApproveExpense = { exp, count ->
                                                    vm.approveDevFundExpense(exp, count, actorName)
                                                }
                                            )

                                            "chat" -> {
                                                val annListState by vm.announcementsState.collectAsStateWithLifecycle()
                                                val chatListState by vm.chatMessagesState.collectAsStateWithLifecycle()
                                                val announcements = (annListState as? UiState.Success)?.data.orEmpty()
                                                val chatMessages = (chatListState as? UiState.Success)?.data.orEmpty()
                                                ChatAndNoticesScreen(
                                                currentUid = vm.currentUserId,
                                                isAdmin = isAdmin,
                                                announcements = announcements,
                                                chatMessages = chatMessages,
                                                onPostAnnouncement = { t, b -> vm.postAnnouncement(t, b, actorName, allMemberUids) },
                                                onSendChat = { msg -> vm.sendChatMessage(msg, actorName, allMemberUids) },
                                                onBack = { moreSubRoute = null }
                                            )
                                            }

                                            "notifications" -> NotificationsScreen(
                                                currentUid = vm.currentUserId,
                                                isAdmin = isAdmin,
                                                notifications = notifications,
                                                onMarkRead = { item -> vm.markNotificationRead(item) },
                                                onSendCustomNotification = { title, message ->
                                                    vm.sendCustomNotification(title, message, "ADMIN_ALERT", actorName, allMemberUids)
                                                },
                                                onBack = { moreSubRoute = null }
                                            )

                                            "audit_logs" -> {
                                                val auditCorrState by vm.correctionsState.collectAsStateWithLifecycle()
                                                val corrections = (auditCorrState as? UiState.Success)?.data.orEmpty()
                                                AuditLogsScreen(
                                                auditLogs = auditLogs,
                                                corrections = corrections,
                                                onBack = { moreSubRoute = null }
                                            )
                                            }

                                            "settings" -> SettingsAndDistributionScreen(
                                                isAdmin = isAdmin,
                                                language = language,
                                                hasSigningPin = hasSigningPin,
                                                deviceAlertsEnabled = deviceAlertsEnabled,
                                                groupMeta = groupMeta,
                                                contributions = contributions,
                                                onVerifyQrInput = { input -> vm.verifySanitizedReceiptInput(input, contributions) },
                                                onSetLanguage = { lang -> vm.setLanguage(lang) },
                                                onSetSigningPin = { pin -> vm.setSigningPin(pin) },
                                                onSetDeviceAlerts = { enabled -> vm.setDeviceAlertsEnabled(enabled) },
                                                onUpdateDistributionUrl = { url -> vm.updateDistributionUrl(url) },
                                                onLockWorkspace = { lockNow() },
                                                onSignOut = handleSignOut,
                                                onBack = { moreSubRoute = null }
                                            )

                                            else -> MoreHubScreen(
                                                unreadNotificationsCount = unreadNotifCount,
                                                pendingSignatureQueueCount = pendingSigCount,
                                                onSelectSubScreen = { route -> moreSubRoute = route },
                                                onLockWorkspace = { lockNow() },
                                                onSignOut = handleSignOut
                                            )
                                        }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp
                        if (useRail) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                NavigationRail {
                                    MainTab.entries.forEach { tab ->
                                        NavigationRailItem(
                                            selected = currentTab == tab,
                                            onClick = {
                                                currentTab = tab
                                                if (tab != MainTab.MORE) moreSubRoute = null
                                            },
                                            icon = {
                                                BadgedBox(
                                                    badge = {
                                                        if (tab == MainTab.CONTRIBUTIONS && pendingSigCount > 0) {
                                                            Badge { Text(pendingSigCount.toString()) }
                                                        } else if (tab == MainTab.MORE && unreadNotifCount > 0) {
                                                            Badge { Text(unreadNotifCount.toString()) }
                                                        }
                                                    }
                                                ) {
                                                    Icon(tab.icon, contentDescription = tabLabel(tab))
                                                }
                                            },
                                            label = { Text(tabLabel(tab), maxLines = 1) },
                                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    NavigationRailItem(
                                        selected = false,
                                        onClick = { lockNow() },
                                        icon = { Icon(Icons.Default.Lock, contentDescription = strings.lockWorkspaceBtn) },
                                        label = { Text("Lock", maxLines = 1) },
                                        modifier = Modifier.testTag("rail_lock_workspace_button")
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    screenContent()
                                }
                            }
                        } else {
                            Scaffold(
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                bottomBar = {
                                    NavigationBar {
                                        MainTab.entries.forEach { tab ->
                                            NavigationBarItem(
                                                selected = currentTab == tab,
                                                onClick = {
                                                    currentTab = tab
                                                    if (tab != MainTab.MORE) moreSubRoute = null
                                                },
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (tab == MainTab.CONTRIBUTIONS && pendingSigCount > 0) {
                                                                Badge { Text(pendingSigCount.toString()) }
                                                            } else if (tab == MainTab.MORE && unreadNotifCount > 0) {
                                                                Badge { Text(unreadNotifCount.toString()) }
                                                            }
                                                        }
                                                    ) {
                                                        Icon(tab.icon, contentDescription = tabLabel(tab))
                                                    }
                                                },
                                                label = { Text(tabLabel(tab), maxLines = 1) },
                                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            ) { navPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(navPadding)
                                ) {
                                    screenContent()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
