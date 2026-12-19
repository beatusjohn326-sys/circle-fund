package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AccountStatus
import com.example.data.Announcement
import com.example.data.AppPreferencesStore
import com.example.data.AuditLog
import com.example.data.BootstrapEligibilityResult
import com.example.data.ChatMessage
import com.example.data.CircleFundFinanceRepository
import com.example.data.CircleFundRepository
import com.example.data.ClassifiedFirestoreError
import com.example.data.Contribution
import com.example.data.CorrectionRecord
import com.example.data.Cycle
import com.example.data.DevFundExpense
import com.example.data.DevelopmentFundCalculator
import com.example.data.FirestoreErrorKind
import com.example.data.GroupMeta
import com.example.data.JoinRequest
import com.example.data.Member
import com.example.data.MemberAuthHash
import com.example.data.MemberLink
import com.example.data.MemberRole
import com.example.data.NotificationItem
import com.example.data.OperationType
import com.example.data.PinVerifyResult
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.RoundType
import com.example.data.RulesDoc
import com.example.data.UiState
import com.example.data.Vote
import com.example.data.VoteCategory
import com.example.data.VoteStatus
import com.example.data.WorkspaceSessionRestoreResult
import com.example.data.classifyFirestoreError
import com.example.data.isDevelopmentFund
import com.example.i18n.AppLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class PendingAdminInitParams(
    val uid: String,
    val groupName: String,
    val tagline: String,
    val adminPhone: String
)

class CircleFundViewModel(
    private val baseRepo: CircleFundRepository,
    private val financeRepo: CircleFundFinanceRepository,
    private val prefs: AppPreferencesStore,
    val currentUserId: String,
    val currentUserEmail: String,
    val isOfficialAdminEmail: Boolean,
    private val defaultDistributionUrl: String,
    private var initialPendingAdminInit: PendingAdminInitParams? = null,
    private val onPendingAdminInitConsumed: () -> Unit = {},
    private val onInitialAdminInitialized: (String) -> Unit = {}
) : ViewModel() {

    private val _isDeviceUnlockedForSync = MutableStateFlow(false)
    val isDeviceUnlockedForSync: StateFlow<Boolean> = _isDeviceUnlockedForSync.asStateFlow()

    private val _isAuthTokenReady = MutableStateFlow<Boolean?>(null)
    val isAuthTokenReady: StateFlow<Boolean?> = _isAuthTokenReady.asStateFlow()

    private val _authTokenError = MutableStateFlow<String?>(null)
    val authTokenError: StateFlow<String?> = _authTokenError.asStateFlow()

    private val _hasTrustedAdminClaim = MutableStateFlow<Boolean?>(null)
    val hasTrustedAdminClaim: StateFlow<Boolean?> = _hasTrustedAdminClaim.asStateFlow()

    private val _isEmptyWorkspaceBootstrapEligible = MutableStateFlow<Boolean?>(null)
    val isEmptyWorkspaceBootstrapEligible: StateFlow<Boolean?> = _isEmptyWorkspaceBootstrapEligible.asStateFlow()

    private val _bootstrapError = MutableStateFlow<ClassifiedFirestoreError?>(null)
    val bootstrapError: StateFlow<ClassifiedFirestoreError?> = _bootstrapError.asStateFlow()

    private val _workspaceInitError = MutableStateFlow<ClassifiedFirestoreError?>(null)
    val workspaceInitError: StateFlow<ClassifiedFirestoreError?> = _workspaceInitError.asStateFlow()

    private val _isWorkspaceInitInProgress = MutableStateFlow(false)
    val isWorkspaceInitInProgress: StateFlow<Boolean> = _isWorkspaceInitInProgress.asStateFlow()

    private val _syncRetryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val memberLinkState: StateFlow<UiState<MemberLink?>> =
        combine(_isDeviceUnlockedForSync, _isAuthTokenReady, _syncRetryTrigger) { unlocked, tokenReady, _ ->
            unlocked && tokenReady == true
        }.flatMapLatest { ready ->
            if (ready) {
                baseRepo.observeMemberLink(currentUserId)
                    .map<MemberLink?, UiState<MemberLink?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val classified = classifyFirestoreError(error, OperationType.GET, "member_links/$currentUserId")
                        emit(UiState.Error(classified.detailSummary(), classified))
                    }
            } else {
                flowOf(UiState.Loading)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val ownJoinRequestState: StateFlow<UiState<JoinRequest?>> =
        combine(_isDeviceUnlockedForSync, _isAuthTokenReady, _hasTrustedAdminClaim, _syncRetryTrigger) { unlocked, tokenReady, hasClaim, _ ->
            unlocked && tokenReady == true && !isOfficialAdminEmail && hasClaim == false
        }.flatMapLatest { shouldObserve ->
            if (shouldObserve) {
                baseRepo.observeOwnJoinRequest(currentUserId)
                    .map<JoinRequest?, UiState<JoinRequest?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val classified = classifyFirestoreError(error, OperationType.GET, "join_requests/$currentUserId")
                        emit(UiState.Error(classified.detailSummary(), classified))
                    }
            } else {
                flowOf(UiState.Success(null))
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val groupMetaState: StateFlow<UiState<GroupMeta?>> =
        combine(
            _isDeviceUnlockedForSync,
            _isAuthTokenReady,
            memberLinkState,
            _hasTrustedAdminClaim,
            _syncRetryTrigger
        ) { unlocked, tokenReady, linkUi, hasClaim, _ ->
            when {
                !unlocked || tokenReady != true || linkUi is UiState.Loading || hasClaim == null -> -1
                linkUi is UiState.Error -> -2
                else -> {
                    val link = (linkUi as? UiState.Success)?.data
                    val isLinkAdmin = link != null &&
                        link.status == AccountStatus.ACTIVE.name &&
                        MemberRole.safe(link.role).isAdminPrivilege()
                    if (hasClaim || isLinkAdmin) 1 else 0
                }
            }
        }.flatMapLatest { mode ->
            when (mode) {
                -1 -> flowOf(UiState.Loading)
                -2 -> flowOf(UiState.Success(null))
                1 -> baseRepo.observeGroupMetaAdmin()
                    .map<GroupMeta?, UiState<GroupMeta?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val classified = classifyFirestoreError(error, OperationType.GET, "group_meta/circle_fund")
                        emit(UiState.Error(classified.detailSummary(), classified))
                    }
                else -> baseRepo.observeGroupMeta(currentUserId)
                    .map<GroupMeta?, UiState<GroupMeta?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val classified = classifyFirestoreError(error, OperationType.LIST, "group_meta")
                        emit(UiState.Error(classified.detailSummary(), classified))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingJoinRequestsState: StateFlow<UiState<List<JoinRequest>>> =
        combine(
            _isDeviceUnlockedForSync,
            _isAuthTokenReady,
            memberLinkState,
            groupMetaState,
            _hasTrustedAdminClaim
        ) { unlocked, tokenReady, linkUi, metaUi, hasClaim ->
            if (!unlocked || tokenReady != true || linkUi is UiState.Loading || metaUi is UiState.Loading || hasClaim == null) {
                return@combine false
            }
            val link = (linkUi as? UiState.Success)?.data
            val meta = (metaUi as? UiState.Success)?.data
            val isLinkAdmin = link != null &&
                link.status == AccountStatus.ACTIVE.name &&
                MemberRole.safe(link.role).isAdminPrivilege()
            val isBoundOwner = isOfficialAdminEmail && meta != null && meta.adminUid == currentUserId
            hasClaim || isLinkAdmin || isBoundOwner
        }.flatMapLatest { authorized ->
            if (authorized) {
                baseRepo.observePendingJoinRequestsForAdmin(currentUserId)
                    .map<List<JoinRequest>, UiState<List<JoinRequest>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val classified = classifyFirestoreError(error, OperationType.LIST, "join_requests")
                        emit(UiState.Error(classified.detailSummary(), classified))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val workspaceSyncReadyFlow: Flow<Boolean> =
        combine(
            _isDeviceUnlockedForSync,
            _isAuthTokenReady,
            memberLinkState,
            groupMetaState,
            _hasTrustedAdminClaim
        ) { unlocked, tokenReady, linkUi, metaUi, hasClaim ->
            if (!unlocked || tokenReady != true || hasClaim == null) return@combine false
            if (linkUi is UiState.Loading || metaUi is UiState.Loading) return@combine false
            val link = (linkUi as? UiState.Success)?.data
            val meta = (metaUi as? UiState.Success)?.data
            val isActiveLink = link != null && link.status == AccountStatus.ACTIVE.name
            val isBoundOwner = isOfficialAdminEmail && meta != null && meta.adminUid == currentUserId
            val hasActiveAdminMeta = hasClaim && meta != null
            hasActiveAdminMeta || isActiveLink || isBoundOwner
        }

    private fun <T> Flow<List<T>>.gatedWhenAuthorized(collectionPath: String): StateFlow<UiState<List<T>>> =
        @OptIn(ExperimentalCoroutinesApi::class)
        combine(workspaceSyncReadyFlow, _syncRetryTrigger) { ready, _ -> ready }
            .flatMapLatest { ready ->
                if (ready) {
                    this@gatedWhenAuthorized
                        .map<List<T>, UiState<List<T>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val classified = classifyFirestoreError(error, OperationType.LIST, collectionPath)
                            emit(UiState.Error(classified.detailSummary(), classified))
                        }
                } else {
                    flowOf(UiState.Loading)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val membersState: StateFlow<UiState<List<Member>>> =
        baseRepo.observeMembers(currentUserId).gatedWhenAuthorized("members")

    val cyclesState: StateFlow<UiState<List<Cycle>>> =
        financeRepo.observeCycles(currentUserId).gatedWhenAuthorized("cycles")

    val roundsState: StateFlow<UiState<List<Round>>> =
        financeRepo.observeRounds(currentUserId).gatedWhenAuthorized("rounds")

    val contributionsState: StateFlow<UiState<List<Contribution>>> =
        financeRepo.observeContributions(currentUserId).gatedWhenAuthorized("contributions")

    val devFundExpensesState: StateFlow<UiState<List<DevFundExpense>>> =
        financeRepo.observeDevFundExpenses(currentUserId).gatedWhenAuthorized("dev_fund_expenses")

    val rulesState: StateFlow<UiState<List<RulesDoc>>> =
        financeRepo.observeRules(currentUserId).gatedWhenAuthorized("rules_docs")

    val votesState: StateFlow<UiState<List<Vote>>> =
        financeRepo.observeVotes(currentUserId).gatedWhenAuthorized("votes")

    val announcementsState: StateFlow<UiState<List<Announcement>>> =
        financeRepo.observeAnnouncements(currentUserId).gatedWhenAuthorized("announcements")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> =
        financeRepo.observeNotifications(currentUserId).gatedWhenAuthorized("notifications")

    val chatMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        financeRepo.observeChatMessages(currentUserId).gatedWhenAuthorized("chat_messages")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        financeRepo.observeAuditLogs(currentUserId).gatedWhenAuthorized("audit_logs")

    val correctionsState: StateFlow<UiState<List<CorrectionRecord>>> =
        financeRepo.observeCorrections(currentUserId).gatedWhenAuthorized("corrections")

    val languageState: StateFlow<AppLanguage> =
        prefs.languageFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val deviceAlertsEnabledState: StateFlow<Boolean> =
        prefs.deviceAlertsEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val _isSessionLoaded = MutableStateFlow(false)
    val isSessionLoaded: StateFlow<Boolean> = _isSessionLoaded.asStateFlow()

    private val _hasSigningPin = MutableStateFlow(false)
    val hasSigningPin: StateFlow<Boolean> = _hasSigningPin.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback = _feedback.asSharedFlow()

    private var adminSyncStarted = false
    private var pendingInitConsumed = false

    init {
        refreshPinState()
        verifyAuthAndBootstrapState(forceRefresh = isOfficialAdminEmail)
    }

    private fun verifyAuthAndBootstrapState(forceRefresh: Boolean) {
        viewModelScope.launch {
            _isSessionLoaded.value = false
            _bootstrapError.value = null
            val tokenRes = baseRepo.ensureAuthTokenReady(forceRefresh = forceRefresh)
            tokenRes.onFailure { err ->
                _isAuthTokenReady.value = false
                val authErr = classifyFirestoreError(err, OperationType.GET, "firebase_auth/token")
                _authTokenError.value = "${authErr.userTitle}: ${authErr.userMessage}"
                _hasTrustedAdminClaim.value = false
                _isEmptyWorkspaceBootstrapEligible.value = false
                _isSessionLoaded.value = true
                return@launch
            }
            _isAuthTokenReady.value = true
            _authTokenError.value = null
            val cachedClaim = baseRepo.hasTrustedOwnerAdminClaim(forceRefresh = false)
            val hasClaim = if (!cachedClaim && isOfficialAdminEmail && forceRefresh) {
                baseRepo.hasTrustedOwnerAdminClaim(forceRefresh = true)
            } else {
                cachedClaim
            }
            _hasTrustedAdminClaim.value = hasClaim

            val pendingInit = if (!pendingInitConsumed) initialPendingAdminInit else null
            if (pendingInit != null && pendingInit.uid == currentUserId && (isOfficialAdminEmail || hasClaim)) {
                pendingInitConsumed = true
                initialPendingAdminInit = null
                onPendingAdminInitConsumed()
                _isWorkspaceInitInProgress.value = true
                _isBusy.value = true
                _workspaceInitError.value = null
                try {
                    val initRes = baseRepo.initializeCircleFundWorkspace(
                        distributionUrl = defaultDistributionUrl,
                        initialAdminPhone = pendingInit.adminPhone,
                        customGroupName = pendingInit.groupName,
                        customTagline = pendingInit.tagline
                    )
                    initRes.onSuccess {
                        _isEmptyWorkspaceBootstrapEligible.value = false
                        _bootstrapError.value = null
                        _workspaceInitError.value = null
                        onInitialAdminInitialized(currentUserId)
                        emitMessage("Circle Fund workspace initialized & unlocked.")
                    }.onFailure { err ->
                        val classified = classifyFirestoreError(err, OperationType.WRITE, "group_meta/circle_fund")
                        _workspaceInitError.value = classified
                        if (classified.kind == FirestoreErrorKind.QUOTA_EXHAUSTED) {
                            _bootstrapError.value = classified
                            _isEmptyWorkspaceBootstrapEligible.value = false
                        } else {
                            _isEmptyWorkspaceBootstrapEligible.value = true
                        }
                        emitMessage(classified.userTitle)
                    }
                } finally {
                    _isBusy.value = false
                    _isWorkspaceInitInProgress.value = false
                }
                _isSessionLoaded.value = true
                return@launch
            }

            when (val eligibility = baseRepo.checkBootstrapEligibility(hasClaim)) {
                BootstrapEligibilityResult.EmptyEligible -> {
                    _bootstrapError.value = null
                    _isEmptyWorkspaceBootstrapEligible.value = true
                }
                BootstrapEligibilityResult.ExistingAuthorized,
                BootstrapEligibilityResult.NotAuthorized -> {
                    _bootstrapError.value = null
                    _isEmptyWorkspaceBootstrapEligible.value = false
                }
                is BootstrapEligibilityResult.Blocked -> {
                    _bootstrapError.value = eligibility.error
                    _isEmptyWorkspaceBootstrapEligible.value = false
                }
            }
            _isSessionLoaded.value = true
        }
    }

    fun retryWorkspaceSync() {
        adminSyncStarted = false
        _bootstrapError.value = null
        _workspaceInitError.value = null
        _syncRetryTrigger.value += 1
        verifyAuthAndBootstrapState(forceRefresh = true)
    }

    fun setDeviceUnlockedForSync(unlocked: Boolean) {
        if (_isDeviceUnlockedForSync.value != unlocked) {
            _isDeviceUnlockedForSync.value = unlocked
        }
    }

    fun refreshPinState() {
        viewModelScope.launch {
            _hasSigningPin.value = prefs.hasPin(currentUserId)
        }
    }

    private fun emitMessage(message: String) {
        _feedback.tryEmit(message)
    }

    private fun friendlyError(
        err: Throwable,
        operationType: OperationType? = null,
        path: String? = null
    ): String {
        val classified = classifyFirestoreError(err, operationType, path)
        return "${classified.userTitle}: ${classified.userMessage}"
    }

    private inline fun runAction(
        successMessage: String? = null,
        operationType: OperationType? = null,
        path: String? = null,
        crossinline block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = block()
                res.onSuccess {
                    if (!successMessage.isNullOrBlank()) emitMessage(successMessage)
                }.onFailure { err ->
                    emitMessage(friendlyError(err, operationType, path))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun initializeWorkspace(
        groupName: String? = null,
        tagline: String? = null,
        initialAdminPhone: String? = null,
        onInitialized: suspend () -> Unit = {}
    ) {
        if (_isBusy.value || _isWorkspaceInitInProgress.value) return
        viewModelScope.launch {
            _isWorkspaceInitInProgress.value = true
            _isBusy.value = true
            _workspaceInitError.value = null
            try {
                val res = baseRepo.initializeCircleFundWorkspace(
                    distributionUrl = defaultDistributionUrl,
                    initialAdminPhone = initialAdminPhone,
                    customGroupName = groupName,
                    customTagline = tagline
                )
                res.onSuccess {
                    _isEmptyWorkspaceBootstrapEligible.value = false
                    _bootstrapError.value = null
                    _workspaceInitError.value = null
                    onInitialized()
                    emitMessage("Circle Fund workspace initialized & unlocked.")
                }.onFailure { err ->
                    val classified = classifyFirestoreError(err, OperationType.WRITE, "group_meta/circle_fund")
                    _workspaceInitError.value = classified
                    if (classified.kind == FirestoreErrorKind.QUOTA_EXHAUSTED) {
                        _bootstrapError.value = classified
                    }
                    emitMessage("${classified.userTitle}: ${classified.userMessage}")
                }
            } finally {
                _isBusy.value = false
                _isWorkspaceInitInProgress.value = false
            }
        }
    }

    fun ensureOwnerAdminLinked() {
        if (adminSyncStarted || _isBusy.value) return
        adminSyncStarted = true
        viewModelScope.launch {
            val res = baseRepo.initializeCircleFundWorkspace(defaultDistributionUrl, null)
            res.onFailure { err ->
                val classified = classifyFirestoreError(err, OperationType.WRITE, "group_meta/circle_fund")
                if (classified.kind == FirestoreErrorKind.QUOTA_EXHAUSTED) {
                    _bootstrapError.value = classified
                }
                emitMessage("${classified.userTitle}: ${classified.userMessage}")
            }
        }
    }

    private var lastSyncedRound4Key: String? = null

    fun syncRound4IfNeeded(isAdmin: Boolean, activeCycleId: String?, rounds: List<Round>, members: List<Member>) {
        if (!isAdmin || members.isEmpty() || rounds.isEmpty()) return
        val cycleRounds = if (activeCycleId.isNullOrBlank()) rounds else rounds.filter { it.cycleId == activeCycleId }.ifEmpty { rounds }
        val round4 = cycleRounds.firstOrNull { it.isDevelopmentFund() && it.roundNumber == 4L }
            ?: rounds.firstOrNull { it.isDevelopmentFund() && it.roundNumber == 4L }
            ?: return
        if (round4.historicalBaseline || round4.status == RoundStatus.ARCHIVED.name) return

        val registeredCount = DevelopmentFundCalculator.registeredMembers(members).size
        val perMember = DevelopmentFundCalculator.effectivePerMemberTarget(round4)
        val expected = DevelopmentFundCalculator.expectedTotal(registeredCount, perMember)
        val syncKey = "${round4.id}:$registeredCount:$perMember:$expected"
        if (lastSyncedRound4Key == syncKey) return
        if (round4.perMemberTarget == perMember && round4.targetAmount == expected) {
            lastSyncedRound4Key = syncKey
            return
        }
        lastSyncedRound4Key = syncKey
        viewModelScope.launch {
            financeRepo.syncRound4DevelopmentFundConfig(round4, members)
        }
    }

    fun lockWorkspace() {
        _isDeviceUnlockedForSync.value = false
    }

    suspend fun prepareLogout() {
        _isDeviceUnlockedForSync.value = false
        prefs.clearSessionOnLogout(currentUserId)
    }

    fun submitJoinOrClaim(
        fullName: String,
        username: String,
        phone: String,
        inviteCode: String,
        personalPassword: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                baseRepo.submitJoinOrClaimRequest(fullName, username, phone, inviteCode, personalPassword)
                    .onSuccess { emitMessage(it) }
                    .onFailure { emitMessage(friendlyError(it, OperationType.WRITE, "join_requests/$currentUserId")) }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun addMember(
        fullName: String,
        username: String,
        phone: String,
        role: MemberRole,
        status: AccountStatus,
        avatarBase64: String? = null,
        onInviteCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                baseRepo.addMemberByAdmin(fullName, username, phone, role, status, avatarBase64, "")
                    .onSuccess { code ->
                        emitMessage("Member created. Invite code: $code")
                        onInviteCreated(code)
                    }
                    .onFailure { emitMessage(friendlyError(it, OperationType.CREATE, "members")) }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun approvePendingMemberDirect(member: Member) {
        runAction("${member.fullName} approved.") {
            baseRepo.approvePendingMemberDirect(member)
        }
    }

    fun approveJoinRequest(request: JoinRequest) {
        runAction("${request.fullName} approved & activated.") {
            baseRepo.approveJoinRequestAndSync(request)
        }
    }

    fun rejectJoinRequest(request: JoinRequest) {
        runAction("Join request declined.") {
            baseRepo.rejectJoinRequest(request)
        }
    }

    fun updateMemberByAdmin(
        member: Member,
        fullName: String,
        phone: String,
        newStatus: AccountStatus?,
        avatarBase64: String?
    ) {
        runAction("Member record updated.") {
            baseRepo.updateMemberInfo(member, fullName, phone, newStatus, avatarBase64)
        }
    }

    fun updateOwnProfile(member: Member, phone: String, avatarBase64: String?) {
        runAction("Profile updated.") {
            baseRepo.updateOwnProfile(member, phone, avatarBase64)
        }
    }

    fun issueResetInvite(member: Member, onIssued: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                baseRepo.issuePasswordOrAccessResetInvite(member)
                    .onSuccess { code ->
                        emitMessage("Reset invite issued: $code")
                        onIssued(code)
                    }
                    .onFailure { emitMessage(friendlyError(it, OperationType.CREATE, "invites")) }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun createRound(
        cycleId: String,
        roundNumber: Long,
        roundName: String,
        roundType: RoundType,
        recipient: Member?,
        targetAmount: Long,
        perMemberTarget: Long,
        notes: String,
        memberUids: List<String>
    ) {
        runAction("Round created.") {
            financeRepo.createRound(
                cycleId, roundNumber, roundName, roundType, recipient,
                targetAmount, perMemberTarget, notes, memberUids
            )
        }
    }

    fun updateRoundConfig(round: Round, targetAmount: Long, status: RoundStatus, notes: String) {
        runAction("Round updated.") {
            financeRepo.updateRoundConfig(round, targetAmount, status, notes)
        }
    }

    fun createContribution(
        round: Round,
        contributor: Member,
        amount: Long,
        method: String,
        note: String,
        evidenceBase64: String?,
        actorName: String,
        memberUids: List<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                financeRepo.createContribution(
                    round, contributor, amount, method, note, evidenceBase64, actorName, memberUids
                ).onSuccess {
                    emitMessage("Contribution recorded. Awaiting contributor signature.")
                }.onFailure {
                    emitMessage(friendlyError(it, OperationType.CREATE, "contributions"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signContribution(
        contribution: Contribution,
        statement: String,
        strokesData: String,
        evidenceBase64: String?
    ) {
        runAction("Contribution digitally signed.") {
            financeRepo.signContribution(contribution, statement, strokesData, evidenceBase64)
        }
    }

    fun verifyOrRejectContribution(
        contribution: Contribution,
        approve: Boolean,
        verifierName: String,
        rejectionReason: String
    ) {
        runAction(if (approve) "Payment verified by Admin." else "Contribution rejected.") {
            financeRepo.verifyOrRejectContribution(contribution, approve, verifierName, rejectionReason)
        }
    }

    fun confirmRecipientReceipt(
        contribution: Contribution,
        round: Round?,
        statement: String,
        confirmerName: String
    ) {
        runAction("Receipt confirmed. Digital receipt finalized!") {
            financeRepo.confirmRecipientReceipt(contribution, round, statement, confirmerName)
        }
    }

    fun disputeContribution(contribution: Contribution, actorName: String, reason: String) {
        runAction("Contribution flagged as disputed.") {
            financeRepo.disputeContribution(contribution, actorName, reason)
        }
    }

    fun createLinkedCorrection(original: Contribution, correctedAmount: Long, reason: String, actorName: String) {
        runAction("Linked correction recorded.") {
            financeRepo.createLinkedCorrection(original, correctedAmount, reason, actorName)
        }
    }

    fun createDevFundExpense(
        cycleId: String,
        amount: Long,
        description: String,
        reason: String,
        evidenceBase64: String?,
        actorName: String,
        memberUids: List<String>
    ) {
        runAction("Development fund expenditure proposed.") {
            financeRepo.createDevFundExpense(cycleId, amount, description, reason, evidenceBase64, actorName, memberUids)
        }
    }

    fun approveDevFundExpense(expense: DevFundExpense, activeMemberCount: Int, actorName: String) {
        runAction("Approval recorded.") {
            financeRepo.approveDevFundExpense(expense, activeMemberCount, actorName)
        }
    }

    fun closeAndArchiveCycle(cycle: Cycle, memberUids: List<String>) {
        runAction("Cycle archived. Group paused & waiting for next cycle readiness.") {
            financeRepo.closeAndArchiveCycle(cycle, memberUids)
        }
    }

    fun toggleCycleReadiness(cycle: Cycle, memberId: String) {
        runAction("Readiness status updated.") {
            financeRepo.toggleCycleReadiness(cycle, memberId)
        }
    }

    fun openNewCycle(
        nextCycleNumber: Long,
        title: String,
        perMemberAmount: Long,
        devFundPerMember: Long,
        members: List<Member>,
        memberUids: List<String>
    ) {
        runAction("New Cycle opened!") {
            financeRepo.openNewCycle(nextCycleNumber, title, perMemberAmount, devFundPerMember, members, memberUids)
        }
    }

    fun acknowledgeRules(rulesDoc: RulesDoc, memberName: String) {
        runAction("Group rules acknowledged.") {
            financeRepo.acknowledgeRules(rulesDoc, memberName)
        }
    }

    fun publishNewRulesVersion(
        nextVersion: Long,
        title: String,
        rulesEn: List<String>,
        rulesSw: List<String>,
        memberUids: List<String>
    ) {
        runAction("Rules v$nextVersion published.") {
            financeRepo.publishNewRulesVersion(nextVersion, title, rulesEn, rulesSw, memberUids)
        }
    }

    fun createVote(
        title: String,
        description: String,
        category: VoteCategory,
        creatorName: String,
        memberUids: List<String>
    ) {
        runAction("Group vote opened.") {
            financeRepo.createVote(title, description, category, creatorName, memberUids)
        }
    }

    fun castVote(vote: Vote, choice: String) {
        runAction("Vote recorded.") {
            financeRepo.castVote(vote, choice)
        }
    }

    fun finalizeVote(vote: Vote, newStatus: VoteStatus, actorName: String) {
        runAction("Vote finalized as ${newStatus.name}.") {
            financeRepo.finalizeVote(vote, newStatus, actorName)
        }
    }

    fun postAnnouncement(title: String, body: String, authorName: String, memberUids: List<String>) {
        runAction("Announcement posted.") {
            financeRepo.postAnnouncement(title, body, authorName, memberUids)
        }
    }

    fun sendChatMessage(text: String, senderName: String, memberUids: List<String>) {
        runAction {
            financeRepo.sendChatMessage(text, senderName, memberUids)
        }
    }

    fun sendCustomNotification(
        title: String,
        message: String,
        type: String,
        actorName: String,
        memberUids: List<String>
    ) {
        runAction("Notification broadcast sent.") {
            financeRepo.sendCustomNotification(title, message, type, actorName, memberUids)
        }
    }

    fun markNotificationRead(item: NotificationItem) {
        viewModelScope.launch {
            financeRepo.markNotificationRead(item)
        }
    }

    fun updateDistributionUrl(url: String) {
        runAction("Distribution link updated.") {
            financeRepo.updateDistributionUrl(url)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefs.setLanguage(language)
        }
    }

    fun setDeviceAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setDeviceAlertsEnabled(enabled)
        }
    }

    fun setSigningPin(pin: String) {
        viewModelScope.launch {
            prefs.setPin(currentUserId, pin)
            _hasSigningPin.value = true
            emitMessage("Signing PIN saved securely on this device.")
        }
    }

    suspend fun verifySigningPin(pin: String): PinVerifyResult =
        prefs.verifyPinWithRateLimit(currentUserId, pin)

    fun verifySanitizedReceiptInput(input: String, contributions: List<Contribution>): Contribution? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val extractedCode = if (trimmed.startsWith("{")) {
            try {
                JSONObject(trimmed).optString("receiptCode", "")
            } catch (_: Exception) {
                ""
            }
        } else {
            trimmed
        }
        if (extractedCode.isBlank()) return null
        return contributions.firstOrNull {
            it.receiptCode.equals(extractedCode, ignoreCase = true) ||
                it.id.equals(extractedCode, ignoreCase = true)
        }
    }

    class Factory(
        private val baseRepo: CircleFundRepository,
        private val financeRepo: CircleFundFinanceRepository,
        private val prefs: AppPreferencesStore,
        private val uid: String,
        private val email: String,
        private val isOfficialAdminEmail: Boolean,
        private val distributionUrl: String,
        private val initialPendingAdminInit: PendingAdminInitParams? = null,
        private val onPendingAdminInitConsumed: () -> Unit = {},
        private val onInitialAdminInitialized: (String) -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CircleFundViewModel(
                baseRepo = baseRepo,
                financeRepo = financeRepo,
                prefs = prefs,
                currentUserId = uid,
                currentUserEmail = email,
                isOfficialAdminEmail = isOfficialAdminEmail,
                defaultDistributionUrl = distributionUrl,
                initialPendingAdminInit = initialPendingAdminInit,
                onPendingAdminInitConsumed = onPendingAdminInitConsumed,
                onInitialAdminInitialized = onInitialAdminInitialized
            ) as T
        }
    }
}
