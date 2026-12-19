package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID

sealed interface BootstrapEligibilityResult {
    data object EmptyEligible : BootstrapEligibilityResult
    data object ExistingAuthorized : BootstrapEligibilityResult
    data object NotAuthorized : BootstrapEligibilityResult
    data class Blocked(val error: ClassifiedFirestoreError) : BootstrapEligibilityResult
}

class CircleFundRepository(
    internal val db: FirebaseFirestore,
    internal val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    internal fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private val workspaceInitMutex = Mutex()

    private data class BootstrapDocWrite(
        val path: String,
        val ref: DocumentReference,
        val data: Map<String, Any>
    )

    companion object {
        const val OFFICIAL_ADMIN_EMAIL = "deeppulsejohn@gmail.com"
        const val MAX_RULE_SAFE_BATCH_WRITES = 7

        fun <T> chunkBootstrapWrites(
            writes: List<T>,
            maxWritesPerBatch: Int = MAX_RULE_SAFE_BATCH_WRITES
        ): List<List<T>> {
            val safeLimit = maxWritesPerBatch.coerceAtLeast(1)
            return if (writes.isEmpty()) emptyList() else writes.chunked(safeLimit)
        }

        fun needsMemberUidsSync(
            existingMemberUids: List<String>,
            targetMemberUids: List<String>
        ): Boolean = !existingMemberUids.containsAll(targetMemberUids)
    }

    internal fun currentUserEmail(): String = auth.currentUser?.email ?: ""

    internal fun isOfficialAdminEmail(): Boolean =
        auth.currentUser?.isEmailVerified == true &&
            auth.currentUser?.email.equals(OFFICIAL_ADMIN_EMAIL, ignoreCase = true)

    suspend fun hasTrustedOwnerAdminClaim(forceRefresh: Boolean = false): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            val tokenResult = if (forceRefresh) {
                try {
                    user.getIdToken(true).await()
                } catch (_: Exception) {
                    user.getIdToken(false).await()
                }
            } else {
                user.getIdToken(false).await()
            }
            val claims = tokenResult.claims
            val roleClaim = (claims["role"] as? String)?.trim()?.uppercase()
            val hasRoleClaim = roleClaim in setOf("OWNER_ADMIN", "OWNER", "ADMIN")
            val hasOwnerAdminFlags =
                (claims["owner"] as? Boolean == true) && (claims["admin"] as? Boolean == true)
            hasRoleClaim || hasOwnerAdminFlags
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureAuthTokenReady(forceRefresh: Boolean = false): Result<String> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No authenticated Firebase user session found."))
        return try {
            val tokenResult = try {
                user.getIdToken(forceRefresh).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (forceRefresh) user.getIdToken(false).await() else throw IllegalStateException("Unable to obtain Firebase ID token.")
            }
            val token = tokenResult?.token
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("Firebase session token is empty. Please reconnect your account."))
            } else {
                Result.success(user.uid)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkBootstrapEligibility(hasTrustedClaim: Boolean = false): BootstrapEligibilityResult {
        if (!hasTrustedClaim && !isOfficialAdminEmail()) return BootstrapEligibilityResult.NotAuthorized
        var currentPath = "group_meta/circle_fund"
        return try {
            val snap = db.collection("group_meta").document("circle_fund").get().await()
            if (!snap.exists()) {
                BootstrapEligibilityResult.EmptyEligible
            } else {
                val uid = auth.currentUser?.uid
                val isOwnerOrClaimed = hasTrustedClaim ||
                    (isOfficialAdminEmail() && !uid.isNullOrBlank() && snap.getString("adminUid") == uid)
                if (isOwnerOrClaimed) {
                    currentPath = "cycles/cycle_1"
                    val cycleSnap = db.collection("cycles").document("cycle_1").get().await()
                    if (!cycleSnap.exists()) {
                        return BootstrapEligibilityResult.EmptyEligible
                    }
                }
                BootstrapEligibilityResult.ExistingAuthorized
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, currentPath)
            BootstrapEligibilityResult.Blocked(classifyFirestoreError(e, OperationType.GET, currentPath))
        }
    }

    suspend fun canBootstrapEmptyWorkspace(hasTrustedClaim: Boolean = false): Boolean =
        checkBootstrapEligibility(hasTrustedClaim) is BootstrapEligibilityResult.EmptyEligible

    internal fun <T> safeObserveList(
        uid: String,
        path: String,
        flowSource: Flow<List<T>>
    ): Flow<List<T>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        emitAll(
            flowSource.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    fun observeMemberLink(uid: String): Flow<MemberLink?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "member_links/$uid"
        emitAll(
            db.collection("member_links").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(MemberLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeOwnJoinRequest(uid: String): Flow<JoinRequest?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "join_requests/$uid"
        emitAll(
            db.collection("join_requests").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(JoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePendingJoinRequestsForAdmin(uid: String): Flow<List<JoinRequest>> =
        safeObserveList(
            uid,
            "join_requests",
            db.collection("join_requests")
                .snapshots()
                .map { snap -> snap.toObjects(JoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeGroupMeta(uid: String): Flow<GroupMeta?> =
        safeObserveList(
            uid,
            "group_meta",
            db.collection("group_meta")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(GroupMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        ).map { it.firstOrNull() }

    fun observeGroupMetaAdmin(): Flow<GroupMeta?> = flow {
        val uid = requireUserId()
        val path = "group_meta/circle_fund"
        emitAll(
            db.collection("group_meta").document("circle_fund")
                .snapshots()
                .map { snap -> snap.toObject(GroupMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMembers(uid: String): Flow<List<Member>> =
        safeObserveList(
            uid,
            "members",
            db.collection("members")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Member::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeMemberAuthHash(uid: String): Flow<MemberAuthHash?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "member_auth_hashes/$uid"
        emitAll(
            db.collection("member_auth_hashes").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(MemberAuthHash::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun verifyAdminPhoneMatches(enteredPhone: String): Result<Unit> {
        val path = "members/member_beatus_john"
        return try {
            requireUserId()
            if (!SecurityUtils.isValidPhoneDigits(enteredPhone)) {
                return Result.failure(IllegalArgumentException("Enter a valid administrator phone number."))
            }
            val enteredNorm = SecurityUtils.normalizePhoneDigits(enteredPhone)
            val snap = db.collection("members").document("member_beatus_john").get().await()
            if (snap.exists()) {
                val savedPhone = snap.getString("phoneNumber").orEmpty()
                if (savedPhone.isNotBlank()) {
                    val savedNorm = SecurityUtils.normalizePhoneDigits(savedPhone)
                    if (enteredNorm != savedNorm) {
                        return Result.failure(
                            IllegalArgumentException("Phone number does not match BEATUS JOHN's authorized administrator record.")
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun initializeCircleFundWorkspace(
        distributionUrl: String,
        initialAdminPhone: String? = null,
        customGroupName: String? = null,
        customTagline: String? = null
    ): Result<Unit> = workspaceInitMutex.withLock {
        var currentOp = OperationType.GET
        var currentPath = "group_meta/circle_fund"
        return@withLock try {
            val uid = requireUserId()
            val metaSnap = db.collection("group_meta").document("circle_fund").get().await()
            val hasClaim = hasTrustedOwnerAdminClaim(forceRefresh = false)
            val resolvedAdminPhone = initialAdminPhone
                ?.trim()
                ?.takeIf { SecurityUtils.isValidPhoneDigits(it) }
                ?.take(25)
                ?: "+255 700 000 002"
            val today = SecurityUtils.todayLabel()
            val resolvedGroupName = customGroupName
                ?.trim()
                ?.takeIf { it.length >= 2 }
                ?.take(40)
                ?: "CIRCLE FUND"
            val resolvedTagline = customTagline
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.take(80)
                ?: "Together We Grow."

            val resolvedMemberUids: List<String>

            if (metaSnap.exists()) {
                // Preserve ALL existing Firestore documents & financial records; non-destructively ensure OWNER_ADMIN link
                val existingAdminUid = metaSnap.getString("adminUid").orEmpty()
                val existingUids = (metaSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                val canAuthorize = hasClaim || (isOfficialAdminEmail() && existingAdminUid == uid)

                if (!canAuthorize) {
                    val denied = classifyFirestoreErrorDetails(
                        codeName = "PERMISSION_DENIED",
                        message = "Existing group_meta/circle_fund belongs to adminUid=$existingAdminUid; current account (uid=$uid, officialEmail=${isOfficialAdminEmail()}, hasClaim=$hasClaim) lacks trusted OWNER_ADMIN privilege.",
                        operationType = OperationType.GET,
                        path = "group_meta/circle_fund"
                    )
                    val ex = CircleFundFirestoreException(denied)
                    handleFirestoreError(ex, OperationType.GET, "group_meta/circle_fund")
                    return@withLock Result.failure(ex)
                }

                currentOp = OperationType.GET
                currentPath = "member_links/$uid"
                val linkRef = db.collection("member_links").document(uid)
                val linkSnap = linkRef.get().await()

                currentOp = OperationType.GET
                currentPath = "members/member_beatus_john"
                val adminMemberRef = db.collection("members").document("member_beatus_john")
                val adminMemberSnap = adminMemberRef.get().await()

                val batch = db.batch()
                var hasWrites = false
                if (!linkSnap.exists()) {
                    batch.set(
                        linkRef,
                        mapOf(
                            "authUid" to uid,
                            "memberId" to "member_beatus_john",
                            "username" to "beatusjohn",
                            "role" to MemberRole.OWNER_ADMIN.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                } else if (linkSnap.getString("role") != MemberRole.OWNER_ADMIN.name ||
                    linkSnap.getString("status") != AccountStatus.ACTIVE.name
                ) {
                    batch.update(
                        linkRef,
                        mapOf(
                            "memberId" to "member_beatus_john",
                            "role" to MemberRole.OWNER_ADMIN.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }

                val updatedUids = (existingUids + uid).distinct().take(25)
                resolvedMemberUids = updatedUids
                val addedNewMemberUid = uid !in existingUids
                val needsMetaUpdate = addedNewMemberUid || (hasClaim && existingAdminUid != uid)
                if (needsMetaUpdate) {
                    batch.update(
                        db.collection("group_meta").document("circle_fund"),
                        mapOf(
                            "adminUid" to uid,
                            "memberUids" to updatedUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }

                if (adminMemberSnap.exists() && (
                        adminMemberSnap.getString("role") != MemberRole.OWNER_ADMIN.name ||
                        adminMemberSnap.getString("authUid") != uid ||
                        adminMemberSnap.getString("status") != AccountStatus.ACTIVE.name ||
                        uid !in ((adminMemberSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty())
                    )
                ) {
                    batch.update(
                        adminMemberRef,
                        mapOf(
                            "authUid" to uid,
                            "role" to MemberRole.OWNER_ADMIN.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "memberUids" to updatedUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }

                if (hasWrites) {
                    currentOp = OperationType.WRITE
                    currentPath = "group_meta/circle_fund (existing admin link batch)"
                    batch.commit().await()
                }
                if (addedNewMemberUid) {
                    currentOp = OperationType.LIST
                    currentPath = "group collections memberUids sync"
                    syncMemberUidAcrossGroupChunked(updatedUids, "member_beatus_john", uid) { op, path ->
                        currentOp = op
                        currentPath = path
                    }
                }
            } else {
                if (!hasClaim && !isOfficialAdminEmail()) {
                    val denied = classifyFirestoreErrorDetails(
                        codeName = "PERMISSION_DENIED",
                        message = "Only the verified OWNER + ADMIN account (deeppulsejohn@gmail.com) may initialize the Circle Fund workspace.",
                        operationType = OperationType.CREATE,
                        path = "group_meta/circle_fund"
                    )
                    val ex = CircleFundFirestoreException(denied)
                    handleFirestoreError(ex, OperationType.CREATE, "group_meta/circle_fund")
                    return@withLock Result.failure(ex)
                }

                resolvedMemberUids = listOf(uid)
                val groupMetaPayload = mapOf(
                    "groupName" to resolvedGroupName,
                    "tagline" to resolvedTagline,
                    "adminUid" to uid,
                    "activeCycleId" to "cycle_1",
                    "groupStatus" to GroupStatus.ACTIVE.name,
                    "distributionUrl" to distributionUrl,
                    "memberUids" to resolvedMemberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val linkRef = db.collection("member_links").document(uid)
                val linkPayload = mapOf(
                    "authUid" to uid,
                    "memberId" to "member_beatus_john",
                    "username" to "beatusjohn",
                    "role" to MemberRole.OWNER_ADMIN.name,
                    "status" to AccountStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                currentOp = OperationType.GET
                currentPath = "member_links/$uid"
                val existingLinkSnap = linkRef.get().await()

                // Phase 1 (Workspace Anchor): <= 2 docs so initial bootstrap rule checks stay strictly under Firestore's 20-call batch ceiling.
                if (!existingLinkSnap.exists()) {
                    val anchorBatch = db.batch()
                    anchorBatch.set(db.collection("group_meta").document("circle_fund"), groupMetaPayload)
                    anchorBatch.set(linkRef, linkPayload)
                    currentOp = OperationType.WRITE
                    currentPath = "group_meta/circle_fund (anchor batch)"
                    anchorBatch.commit().await()
                } else {
                    currentOp = OperationType.CREATE
                    currentPath = "group_meta/circle_fund"
                    db.collection("group_meta").document("circle_fund").set(groupMetaPayload).await()
                    if (existingLinkSnap.getString("role") != MemberRole.OWNER_ADMIN.name ||
                        existingLinkSnap.getString("status") != AccountStatus.ACTIVE.name ||
                        existingLinkSnap.getString("memberId") != "member_beatus_john"
                    ) {
                        currentOp = OperationType.UPDATE
                        currentPath = "member_links/$uid"
                        linkRef.update(
                            mapOf(
                                "memberId" to "member_beatus_john",
                                "username" to "beatusjohn",
                                "role" to MemberRole.OWNER_ADMIN.name,
                                "status" to AccountStatus.ACTIVE.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            // Phase 2 (Founding Seed Batches): only populate missing founding documents when cycles/cycle_1 does not exist yet.
            currentOp = OperationType.GET
            currentPath = "cycles/cycle_1"
            val cycleSnap = db.collection("cycles").document("cycle_1").get().await()
            if (!cycleSnap.exists()) {
                val foundingSpecs = listOf(
                    BootstrapDocWrite(
                        path = "members/member_beatus_john",
                        ref = db.collection("members").document("member_beatus_john"),
                        data = mapOf(
                            "fullName" to "BEATUS JOHN",
                            "username" to "beatusjohn",
                            "phoneNumber" to resolvedAdminPhone,
                            "role" to MemberRole.OWNER_ADMIN.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "authUid" to uid,
                            "avatarEmoji" to "BJ",
                            "joinedDateLabel" to today,
                            "inviteCode" to "",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "members/member_melikiadi_migiro",
                        ref = db.collection("members").document("member_melikiadi_migiro"),
                        data = mapOf(
                            "fullName" to "MELIKIADI MIGIRO",
                            "username" to "melikiadi",
                            "phoneNumber" to "+255 700 000 001",
                            "role" to MemberRole.MEMBER.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "authUid" to "",
                            "avatarEmoji" to "MM",
                            "joinedDateLabel" to today,
                            "inviteCode" to "CF-MELI-01",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "members/member_mkama_magafu",
                        ref = db.collection("members").document("member_mkama_magafu"),
                        data = mapOf(
                            "fullName" to "MKAMA MAGAFU",
                            "username" to "mkama",
                            "phoneNumber" to "+255 700 000 003",
                            "role" to MemberRole.MEMBER.name,
                            "status" to AccountStatus.ACTIVE.name,
                            "authUid" to "",
                            "avatarEmoji" to "MG",
                            "joinedDateLabel" to today,
                            "inviteCode" to "CF-MKAMA-03",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "invites/CF-MELI-01",
                        ref = db.collection("invites").document("CF-MELI-01"),
                        data = mapOf(
                            "memberId" to "member_melikiadi_migiro",
                            "username" to "melikiadi",
                            "fullName" to "MELIKIADI MIGIRO",
                            "role" to "MEMBER",
                            "used" to false,
                            "adminUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "invites/CF-MKAMA-03",
                        ref = db.collection("invites").document("CF-MKAMA-03"),
                        data = mapOf(
                            "memberId" to "member_mkama_magafu",
                            "username" to "mkama",
                            "fullName" to "MKAMA MAGAFU",
                            "role" to "MEMBER",
                            "used" to false,
                            "adminUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "cycles/cycle_1",
                        ref = db.collection("cycles").document("cycle_1"),
                        data = mapOf(
                            "cycleNumber" to 1L,
                            "title" to "Cycle 1 — Founding Cycle",
                            "status" to CycleStatus.ACTIVE.name,
                            "roundCount" to 4L,
                            "readinessMemberIds" to emptyList<String>(),
                            "notes" to "Founding 4-round Circle Fund cycle with Round 1 historical record preserved.",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "rounds/round_1",
                        ref = db.collection("rounds").document("round_1"),
                        data = mapOf(
                            "cycleId" to "cycle_1",
                            "roundNumber" to 1L,
                            "roundName" to "Round 1 — MELIKIADI MIGIRO",
                            "roundType" to RoundType.MEMBER_PAYOUT.name,
                            "recipientMemberId" to "member_melikiadi_migiro",
                            "recipientAuthUid" to "",
                            "recipientName" to "MELIKIADI MIGIRO",
                            "targetAmount" to 300000L,
                            "perMemberTarget" to 100000L,
                            "amountCollected" to 300000L,
                            "status" to RoundStatus.COMPLETED.name,
                            "historicalBaseline" to true,
                            "startDateLabel" to today,
                            "completionDateLabel" to today,
                            "notes" to "Historical contribution amount recorded: TSh 300,000 (not an outstanding balance).",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "rounds/round_2",
                        ref = db.collection("rounds").document("round_2"),
                        data = mapOf(
                            "cycleId" to "cycle_1",
                            "roundNumber" to 2L,
                            "roundName" to "Round 2 — BEATUS JOHN",
                            "roundType" to RoundType.MEMBER_PAYOUT.name,
                            "recipientMemberId" to "member_beatus_john",
                            "recipientAuthUid" to uid,
                            "recipientName" to "BEATUS JOHN",
                            "targetAmount" to 300000L,
                            "perMemberTarget" to 100000L,
                            "amountCollected" to 0L,
                            "status" to RoundStatus.ACTIVE.name,
                            "historicalBaseline" to false,
                            "startDateLabel" to today,
                            "completionDateLabel" to "",
                            "notes" to "Active recipient round for BEATUS JOHN. Irregular contribution dates supported.",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "rounds/round_3",
                        ref = db.collection("rounds").document("round_3"),
                        data = mapOf(
                            "cycleId" to "cycle_1",
                            "roundNumber" to 3L,
                            "roundName" to "Round 3 — MKAMA MAGAFU",
                            "roundType" to RoundType.MEMBER_PAYOUT.name,
                            "recipientMemberId" to "member_mkama_magafu",
                            "recipientAuthUid" to "",
                            "recipientName" to "MKAMA MAGAFU",
                            "targetAmount" to 300000L,
                            "perMemberTarget" to 100000L,
                            "amountCollected" to 0L,
                            "status" to RoundStatus.UPCOMING.name,
                            "historicalBaseline" to false,
                            "startDateLabel" to "",
                            "completionDateLabel" to "",
                            "notes" to "Upcoming payout round for MKAMA MAGAFU.",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "rounds/round_4",
                        ref = db.collection("rounds").document("round_4"),
                        data = mapOf(
                            "cycleId" to "cycle_1",
                            "roundNumber" to 4L,
                            "roundName" to "Round 4 — GROUP DEVELOPMENT FUND",
                            "roundType" to RoundType.DEVELOPMENT_FUND.name,
                            "recipientMemberId" to DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
                            "recipientAuthUid" to uid,
                            "recipientName" to "GROUP DEVELOPMENT FUND",
                            "targetAmount" to DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH * 3L,
                            "perMemberTarget" to DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH,
                            "amountCollected" to 0L,
                            "status" to RoundStatus.UPCOMING.name,
                            "historicalBaseline" to false,
                            "startDateLabel" to "",
                            "completionDateLabel" to "",
                            "notes" to "3 registered members x TSh 50,000 = TSh 150,000 Group Development Fund.",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "contributions/contrib_hist_round_1",
                        ref = db.collection("contributions").document("contrib_hist_round_1"),
                        data = mapOf(
                            "cycleId" to "cycle_1",
                            "roundId" to "round_1",
                            "roundName" to "Round 1 — MELIKIADI MIGIRO",
                            "contributorMemberId" to "member_beatus_john",
                            "contributorUid" to uid,
                            "contributorName" to "Group Historical Record",
                            "recipientMemberId" to "member_melikiadi_migiro",
                            "recipientUid" to "",
                            "recipientName" to "MELIKIADI MIGIRO",
                            "amount" to 300000L,
                            "paymentMethod" to "HISTORICAL_RECORD",
                            "referenceNote" to "Historical baseline contribution recorded by the group (TSh 300,000).",
                            "status" to ContributionStatus.COMPLETED.name,
                            "historicalBaseline" to true,
                            "contributorSigned" to true,
                            "contributorSignStatement" to "Historical record acknowledged by founding group.",
                            "contributorSignatureHash" to SecurityUtils.sha256Hex("HIST-ROUND-1-300000"),
                            "contributorSignatureStrokes" to "",
                            "contributorSignedAtLabel" to today,
                            "adminVerified" to true,
                            "adminVerifierUid" to uid,
                            "adminVerifierName" to "BEATUS JOHN",
                            "adminVerifiedAtLabel" to today,
                            "rejectionReason" to "",
                            "recipientConfirmed" to true,
                            "recipientConfirmerUid" to uid,
                            "recipientConfirmStatement" to "Historical Round 1 completion preserved.",
                            "recipientConfirmedAtLabel" to today,
                            "receiptCode" to "CF-HIST-R1",
                            "createdByUid" to uid,
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "rules_docs/rules_v1",
                        ref = db.collection("rules_docs").document("rules_v1"),
                        data = mapOf(
                            "versionNumber" to 1L,
                            "title" to "Circle Fund Constitution v1",
                            "rulesEn" to listOf(
                                "1. Only approved members can access the group.",
                                "2. Every contribution must be recorded.",
                                "3. Contributors must confirm their own contributions.",
                                "4. The administrator must independently verify contributions.",
                                "5. Recipients must acknowledge receipt.",
                                "6. Confirmed financial records cannot be silently deleted.",
                                "7. Group development funds must be accounted for separately.",
                                "8. Changes to important group agreements require member approval."
                            ),
                            "rulesSw" to listOf(
                                "1. Wanachama walioidhinishwa pekee ndio wanaoweza kufikia kikundi.",
                                "2. Kila mchango lazima urekodiwe.",
                                "3. Wachangiaji lazima wathibitishe michango yao wenyewe.",
                                "4. Msimamizi lazima athibitishe michango kwa kujitegemea.",
                                "5. Wapokeaji lazima wathibitishe kupokea fedha.",
                                "6. Rekodi zilizothibitishwa haziwezi kufutwa kimyakimya.",
                                "7. Mfuko wa maendeleo ya kikundi lazima uhesabiwe kando.",
                                "8. Mabadiliko ya makubaliano muhimu yanahitaji idhini ya wanachama."
                            ),
                            "acceptedMemberUids" to listOf(uid),
                            "acceptanceRecords" to listOf("BEATUS JOHN ($today)"),
                            "updatedByName" to "BEATUS JOHN",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "announcements/ann_welcome",
                        ref = db.collection("announcements").document("ann_welcome"),
                        data = mapOf(
                            "title" to "Welcome to Circle Fund",
                            "body" to "Round 1 historical record (TSh 300,000) is preserved. Round 2 for BEATUS JOHN is now open for contributions.",
                            "authorUid" to uid,
                            "authorName" to "BEATUS JOHN",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    BootstrapDocWrite(
                        path = "audit_logs/audit_init",
                        ref = db.collection("audit_logs").document("audit_init"),
                        data = mapOf(
                            "actorUid" to uid,
                            "actorName" to "BEATUS JOHN",
                            "action" to "WORKSPACE_INITIALIZED",
                            "entityType" to "GROUP_META",
                            "entityId" to "circle_fund",
                            "previousValue" to "",
                            "newValue" to "3 founding members, Cycle 1, Rounds 1-4, Rules v1",
                            "reason" to "Initial Circle Fund workspace setup",
                            "memberUids" to resolvedMemberUids,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                )

                val missingWrites = mutableListOf<BootstrapDocWrite>()
                for (spec in foundingSpecs) {
                    if (spec.path == "cycles/cycle_1") {
                        missingWrites.add(spec)
                    } else {
                        currentOp = OperationType.GET
                        currentPath = spec.path
                        if (!spec.ref.get().await().exists()) {
                            missingWrites.add(spec)
                        }
                    }
                }

                val batches = chunkBootstrapWrites(missingWrites, MAX_RULE_SAFE_BATCH_WRITES)
                batches.forEachIndexed { idx, chunk ->
                    val seedBatch = db.batch()
                    chunk.forEach { writeSpec ->
                        seedBatch.set(writeSpec.ref, writeSpec.data)
                    }
                    currentOp = OperationType.WRITE
                    currentPath = "${chunk.first().path} (founding batch ${idx + 1}/${batches.size}, ${chunk.size} docs)"
                    seedBatch.commit().await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            val classified = classifyFirestoreError(e, currentOp, currentPath)
            Result.failure(CircleFundFirestoreException(classified, e))
        }
    }

    suspend fun submitJoinOrClaimRequest(
        fullName: String,
        username: String,
        phoneNumber: String,
        inviteCodeInput: String,
        personalPasswordInput: String = ""
    ): Result<String> {
        val uid = requireUserId()
        val path = "join_requests/$uid"
        return try {
            val cleanName = fullName.trim()
            val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
            val cleanInvite = inviteCodeInput.trim().uppercase()
            val cleanPassword = personalPasswordInput.trim()
            require(cleanName.length >= 2) { "Full name is required (min 2 chars)." }
            require(cleanUser.length >= 2) { "Username must be at least 2 characters." }

            var targetMemberId = ""
            if (cleanInvite.isNotBlank()) {
                val inviteSnap = db.collection("invites").document(cleanInvite).get().await()
                if (!inviteSnap.exists()) {
                    return Result.failure(IllegalArgumentException("Invite code not found."))
                }
                val invite = inviteSnap.toObject(Invite::class.java)
                if (invite == null || invite.used) {
                    return Result.failure(IllegalArgumentException("This invite code has already been used."))
                }
                if (invite.initialPassHash.isNotBlank()) {
                    if (cleanPassword.length < 4 ||
                        SecurityUtils.hashMemberPassword(cleanPassword, invite.initialPassSalt) != invite.initialPassHash
                    ) {
                        return Result.failure(IllegalArgumentException("Initial password does not match Admin invite."))
                    }
                }
                targetMemberId = invite.memberId
            }

            val existingAuthHashSnap = if (cleanPassword.length >= 4) {
                db.collection("member_auth_hashes").document(uid).get().await()
            } else null

            val batch = db.batch()
            batch.set(
                db.collection("join_requests").document(uid),
                mapOf(
                    "authUid" to uid,
                    "fullName" to cleanName,
                    "username" to cleanUser,
                    "phoneNumber" to phoneNumber.trim().take(25),
                    "inviteCode" to cleanInvite,
                    "targetMemberId" to targetMemberId,
                    "status" to "PENDING_APPROVAL",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("member_links").document(uid),
                mapOf(
                    "authUid" to uid,
                    "memberId" to (targetMemberId.ifBlank { "pending_$uid" }),
                    "username" to cleanUser,
                    "role" to MemberRole.MEMBER.name,
                    "status" to AccountStatus.PENDING_APPROVAL.name,
                    "inviteCode" to cleanInvite,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (cleanPassword.length >= 4 && existingAuthHashSnap != null) {
                val salt = SecurityUtils.generateSaltHex()
                val hash = SecurityUtils.hashMemberPassword(cleanPassword, salt)
                if (existingAuthHashSnap.exists()) {
                    batch.update(
                        db.collection("member_auth_hashes").document(uid),
                        mapOf(
                            "passSalt" to salt,
                            "passHash" to hash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        db.collection("member_auth_hashes").document(uid),
                        mapOf(
                            "authUid" to uid,
                            "passSalt" to salt,
                            "passHash" to hash,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(if (targetMemberId.isNotBlank()) "Invite matched! Awaiting Admin activation." else "Registration submitted for Admin approval.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addMemberByAdmin(
        fullName: String,
        username: String,
        phoneNumber: String,
        role: MemberRole,
        status: AccountStatus,
        avatarPhotoBase64: String? = null,
        initialPassword: String = ""
    ): Result<String> {
        val path = "members"
        return try {
            val adminUid = requireUserId()
            val cleanName = fullName.trim()
            val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
            val cleanInitPwd = initialPassword.trim()
            require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
            require(cleanUser.length >= 2) { "Username must be at least 2 characters." }
            if (cleanInitPwd.isNotBlank()) {
                require(cleanInitPwd.length >= 4) { "Initial password must be at least 4 characters." }
            }

            val memberId = "member_${cleanUser}_${UUID.randomUUID().toString().take(4)}"
            val inviteCode = "CF-${cleanUser.take(5).uppercase()}-${(10..99).random()}"
            val metaSnap = db.collection("group_meta").document("circle_fund").get().await()
            val existingUids = (metaSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: listOf(adminUid)

            val payload = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "username" to cleanUser,
                "phoneNumber" to phoneNumber.trim().take(25),
                "role" to role.name,
                "status" to status.name,
                "authUid" to "",
                "avatarEmoji" to SecurityUtils.initialsFor(cleanName),
                "joinedDateLabel" to SecurityUtils.todayLabel(),
                "inviteCode" to inviteCode,
                "memberUids" to existingUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarPhotoBase64 != null) {
                payload["avatarPhotoBase64"] = avatarPhotoBase64
            }

            val invitePayload = mutableMapOf<String, Any>(
                "memberId" to memberId,
                "username" to cleanUser,
                "fullName" to cleanName,
                "role" to "MEMBER",
                "used" to false,
                "adminUid" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanInitPwd.length >= 4) {
                val salt = SecurityUtils.generateSaltHex()
                invitePayload["initialPassSalt"] = salt
                invitePayload["initialPassHash"] = SecurityUtils.hashMemberPassword(cleanInitPwd, salt)
            }

            val batch = db.batch()
            batch.set(db.collection("members").document(memberId), payload)
            batch.set(db.collection("invites").document(inviteCode), invitePayload)
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to adminUid,
                    "actorName" to "BEATUS JOHN",
                    "action" to "MEMBER_ADDED",
                    "entityType" to "MEMBER",
                    "entityId" to memberId,
                    "previousValue" to "",
                    "newValue" to "$cleanName (@$cleanUser) [$status]",
                    "reason" to "Admin created member account and invite $inviteCode",
                    "memberUids" to existingUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(inviteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approvePendingMemberDirect(member: Member): Result<Unit> {
        val path = "members/${member.id}"
        return try {
            val adminUid = requireUserId()
            val metaSnap = db.collection("group_meta").document("circle_fund").get().await()
            val currentUids = (metaSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: listOf(adminUid)
            val updatedUids = if (member.authUid.isNotBlank()) {
                (currentUids + member.authUid).distinct().take(25)
            } else {
                currentUids
            }

            val batch = db.batch()
            batch.update(
                db.collection("members").document(member.id),
                mapOf(
                    "status" to AccountStatus.ACTIVE.name,
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (member.authUid.isNotBlank()) {
                val linkSnap = db.collection("member_links").document(member.authUid).get().await()
                if (linkSnap.exists()) {
                    batch.update(
                        db.collection("member_links").document(member.authUid),
                        mapOf(
                            "memberId" to member.id,
                            "status" to AccountStatus.ACTIVE.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val joinSnap = db.collection("join_requests").document(member.authUid).get().await()
                if (joinSnap.exists()) {
                    batch.update(
                        db.collection("join_requests").document(member.authUid),
                        mapOf(
                            "status" to "APPROVED",
                            "targetMemberId" to member.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.update(
                    db.collection("group_meta").document("circle_fund"),
                    mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to adminUid,
                    "actorName" to "BEATUS JOHN",
                    "action" to "MEMBER_APPROVED",
                    "entityType" to "MEMBER",
                    "entityId" to member.id,
                    "previousValue" to member.status,
                    "newValue" to AccountStatus.ACTIVE.name,
                    "reason" to "Admin approved member account",
                    "memberUids" to updatedUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            if (member.authUid.isNotBlank() && member.authUid !in currentUids) {
                runCatching {
                    syncMemberUidAcrossGroupChunked(updatedUids, member.id, member.authUid)
                }.onFailure { syncErr ->
                    handleFirestoreError(syncErr, OperationType.UPDATE, "group collections (memberUids sync)")
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveJoinRequestAndSync(request: JoinRequest): Result<Unit> {
        val path = "join_requests/${request.authUid}"
        return try {
            val adminUid = requireUserId()
            val metaSnap = db.collection("group_meta").document("circle_fund").get().await()
            val currentUids = (metaSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: listOf(adminUid)
            val updatedUids = (currentUids + request.authUid).distinct().take(25)

            val memberId = request.targetMemberId.ifBlank {
                "member_${request.username.take(12)}_${request.authUid.take(4)}"
            }

            val batch = db.batch()
            batch.update(
                db.collection("join_requests").document(request.authUid),
                mapOf(
                    "status" to "APPROVED",
                    "targetMemberId" to memberId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("member_links").document(request.authUid),
                mapOf(
                    "authUid" to request.authUid,
                    "memberId" to memberId,
                    "username" to request.username,
                    "role" to MemberRole.MEMBER.name,
                    "status" to AccountStatus.ACTIVE.name,
                    "inviteCode" to request.inviteCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val memberRef = db.collection("members").document(memberId)
            val memberSnap = memberRef.get().await()
            if (memberSnap.exists()) {
                batch.update(
                    memberRef,
                    mapOf(
                        "authUid" to request.authUid,
                        "status" to AccountStatus.ACTIVE.name,
                        "memberUids" to updatedUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    memberRef,
                    mapOf(
                        "fullName" to request.fullName,
                        "username" to request.username,
                        "phoneNumber" to request.phoneNumber,
                        "role" to MemberRole.MEMBER.name,
                        "status" to AccountStatus.ACTIVE.name,
                        "authUid" to request.authUid,
                        "avatarEmoji" to SecurityUtils.initialsFor(request.fullName),
                        "joinedDateLabel" to SecurityUtils.todayLabel(),
                        "inviteCode" to request.inviteCode,
                        "memberUids" to updatedUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (request.inviteCode.isNotBlank()) {
                val inviteRef = db.collection("invites").document(request.inviteCode)
                if (inviteRef.get().await().exists()) {
                    batch.update(
                        inviteRef,
                        mapOf("used" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }

            // Grant memberUids read visibility across existing group documents & bind any open rounds/contributions for this memberId
            batch.update(
                db.collection("group_meta").document("circle_fund"),
                mapOf("memberUids" to updatedUids, "updatedAt" to FieldValue.serverTimestamp())
            )

            val notifId = "notif_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "title" to "Member Approved",
                    "message" to "${request.fullName} (@${request.username}) has been approved and activated.",
                    "type" to "MEMBER_APPROVED",
                    "actorUid" to adminUid,
                    "readByUids" to listOf(adminUid),
                    "memberUids" to updatedUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to adminUid,
                    "actorName" to "BEATUS JOHN",
                    "action" to "MEMBER_APPROVED",
                    "entityType" to "MEMBER",
                    "entityId" to memberId,
                    "previousValue" to "PENDING_APPROVAL",
                    "newValue" to "ACTIVE (uid=${request.authUid})",
                    "reason" to "Admin approved member registration",
                    "memberUids" to updatedUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            if (request.authUid !in currentUids || request.targetMemberId.isNotBlank()) {
                runCatching {
                    syncMemberUidAcrossGroupChunked(updatedUids, memberId, request.authUid)
                }.onFailure { syncErr ->
                    handleFirestoreError(syncErr, OperationType.UPDATE, "group collections (memberUids sync)")
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncMemberUidAcrossGroupChunked(
        updatedUids: List<String>,
        linkedMemberId: String? = null,
        linkedAuthUid: String? = null,
        onStep: (OperationType, String) -> Unit = { _, _ -> }
    ) {
        val collections = listOf(
            "members", "cycles", "rounds", "contributions",
            "dev_fund_expenses", "rules_docs", "votes",
            "announcements", "notifications", "chat_messages", "audit_logs", "corrections"
        )
        var currentBatch = db.batch()
        var opCount = 0
        for (col in collections) {
            onStep(OperationType.LIST, col)
            val snaps = db.collection(col).get().await()
            for (doc in snaps.documents) {
                val updates = buildSyncUpdatesForDocIfNeeded(col, doc, updatedUids, linkedMemberId, linkedAuthUid)
                    ?: continue
                currentBatch.update(doc.reference, updates)
                opCount++
                if (opCount >= MAX_RULE_SAFE_BATCH_WRITES) {
                    onStep(OperationType.WRITE, "$col (memberUids sync batch)")
                    currentBatch.commit().await()
                    currentBatch = db.batch()
                    opCount = 0
                }
            }
        }
        if (opCount > 0) {
            onStep(OperationType.WRITE, "group collections (memberUids sync batch)")
            currentBatch.commit().await()
        }
    }

    private fun buildSyncUpdatesForDocIfNeeded(
        col: String,
        doc: DocumentSnapshot,
        updatedUids: List<String>,
        linkedMemberId: String?,
        linkedAuthUid: String?
    ): Map<String, Any>? {
        val existingMemberUids = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val needsUidUpdate = needsMemberUidsSync(existingMemberUids, updatedUids)
        val needsRoundAuthBackfill = col == "rounds" &&
            linkedMemberId != null &&
            linkedAuthUid != null &&
            doc.getString("recipientMemberId") == linkedMemberId &&
            doc.getString("recipientAuthUid") != linkedAuthUid
        val needsContribContributorBackfill = col == "contributions" &&
            linkedMemberId != null &&
            linkedAuthUid != null &&
            doc.getString("status") != ContributionStatus.COMPLETED.name &&
            doc.getString("contributorMemberId") == linkedMemberId &&
            doc.getString("contributorUid").isNullOrBlank()
        val needsContribRecipientBackfill = col == "contributions" &&
            linkedMemberId != null &&
            linkedAuthUid != null &&
            doc.getString("status") != ContributionStatus.COMPLETED.name &&
            doc.getString("recipientMemberId") == linkedMemberId &&
            doc.getString("recipientUid").isNullOrBlank()

        if (!needsUidUpdate && !needsRoundAuthBackfill && !needsContribContributorBackfill && !needsContribRecipientBackfill) {
            return null
        }

        val updates = mutableMapOf<String, Any>("memberUids" to updatedUids)
        if (needsRoundAuthBackfill) {
            updates["recipientAuthUid"] = requireNotNull(linkedAuthUid)
        }
        if (needsContribContributorBackfill) {
            updates["contributorUid"] = requireNotNull(linkedAuthUid)
        }
        if (needsContribRecipientBackfill) {
            updates["recipientUid"] = requireNotNull(linkedAuthUid)
        }
        if (col != "audit_logs" && col != "corrections" && col != "chat_messages" && doc.getString("status") != ContributionStatus.COMPLETED.name) {
            updates["updatedAt"] = FieldValue.serverTimestamp()
        }
        return updates
    }

    suspend fun rejectJoinRequest(request: JoinRequest): Result<Unit> {
        val path = "join_requests/${request.authUid}"
        return try {
            val adminUid = requireUserId()
            val metaSnap = db.collection("group_meta").document("circle_fund").get().await()
            val currentUids = (metaSnap.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: listOf(adminUid)
            val linkSnap = db.collection("member_links").document(request.authUid).get().await()
            val batch = db.batch()
            batch.update(
                db.collection("join_requests").document(request.authUid),
                mapOf("status" to "REJECTED", "updatedAt" to FieldValue.serverTimestamp())
            )
            if (linkSnap.exists()) {
                batch.update(
                    db.collection("member_links").document(request.authUid),
                    mapOf("status" to AccountStatus.REJECTED.name, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to adminUid,
                    "actorName" to (auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "JOIN_REQUEST_REJECTED",
                    "entityType" to "JOIN_REQUEST",
                    "entityId" to request.authUid,
                    "previousValue" to request.status,
                    "newValue" to "REJECTED",
                    "reason" to "Admin declined join request for ${request.fullName}",
                    "memberUids" to currentUids.ifEmpty { listOf(adminUid) },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberInfo(
        member: Member,
        fullName: String,
        phoneNumber: String,
        newStatus: AccountStatus? = null,
        avatarPhotoBase64: String? = member.avatarPhotoBase64
    ): Result<Unit> {
        val path = "members/${member.id}"
        return try {
            val actorUid = requireUserId()
            val cleanName = fullName.trim()
            require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
            if (newStatus != null && newStatus != AccountStatus.ACTIVE && MemberRole.safe(member.role) == MemberRole.OWNER_ADMIN) {
                return Result.failure(IllegalArgumentException("The primary OWNER + ADMIN account cannot be deactivated or rejected."))
            }

            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "phoneNumber" to phoneNumber.trim().take(25),
                "avatarEmoji" to SecurityUtils.initialsFor(cleanName),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarPhotoBase64 != null) {
                updates["avatarPhotoBase64"] = avatarPhotoBase64
            }
            if (newStatus != null) {
                updates["status"] = newStatus.name
            }

            val batch = db.batch()
            batch.update(db.collection("members").document(member.id), updates)
            if (newStatus != null && member.authUid.isNotBlank()) {
                val linkSnap = db.collection("member_links").document(member.authUid).get().await()
                if (linkSnap.exists()) {
                    batch.update(
                        db.collection("member_links").document(member.authUid),
                        mapOf("status" to newStatus.name, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to (auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "MEMBER_UPDATED",
                    "entityType" to "MEMBER",
                    "entityId" to member.id,
                    "previousValue" to "${member.fullName} [${member.status}]",
                    "newValue" to "$cleanName [${newStatus?.name ?: member.status}]",
                    "reason" to "Profile or status update",
                    "memberUids" to member.memberUids.ifEmpty { listOf(actorUid) },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        member: Member,
        phoneNumber: String,
        avatarPhotoBase64: String?
    ): Result<Unit> {
        val path = "members/${member.id}"
        return try {
            val uid = requireUserId()
            check(member.authUid == uid) { "Cannot edit another member's profile." }
            val updates = mutableMapOf<String, Any>(
                "phoneNumber" to phoneNumber.trim().take(25),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarPhotoBase64 != null) {
                updates["avatarPhotoBase64"] = avatarPhotoBase64
            }
            db.collection("members").document(member.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun issuePasswordOrAccessResetInvite(member: Member): Result<String> {
        val path = "invites"
        return try {
            val adminUid = requireUserId()
            val newCode = "CF-RST-${member.username.take(4).uppercase()}-${(100..999).random()}"
            val batch = db.batch()
            batch.set(
                db.collection("invites").document(newCode),
                mapOf(
                    "memberId" to member.id,
                    "username" to member.username,
                    "fullName" to member.fullName,
                    "role" to "MEMBER",
                    "used" to false,
                    "adminUid" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("members").document(member.id),
                mapOf("inviteCode" to newCode, "updatedAt" to FieldValue.serverTimestamp())
            )
            val logId = "audit_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "actorUid" to adminUid,
                    "actorName" to (auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "ACCESS_RESET_ISSUED",
                    "entityType" to "MEMBER",
                    "entityId" to member.id,
                    "previousValue" to "Existing credentials untouched",
                    "newValue" to "New reset invite issued ($newCode)",
                    "reason" to "Admin initiated password/access reset without viewing secret",
                    "memberUids" to member.memberUids.ifEmpty { listOf(adminUid) },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMemberPasswordHash(
        currentPassword: String?,
        newPassword: String
    ): Result<Unit> {
        val uid = requireUserId()
        val path = "member_auth_hashes/$uid"
        return try {
            val cleanNew = newPassword.trim()
            require(cleanNew.length >= 4) { "Password must be at least 4 characters." }
            val docRef = db.collection("member_auth_hashes").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(MemberAuthHash::class.java)
                if (existing != null && existing.passHash.isNotBlank()) {
                    val cleanCurr = currentPassword?.trim().orEmpty()
                    if (cleanCurr.isBlank() ||
                        SecurityUtils.hashMemberPassword(cleanCurr, existing.passSalt) != existing.passHash
                    ) {
                        return Result.failure(IllegalArgumentException("Current password is incorrect."))
                    }
                }
                val newSalt = SecurityUtils.generateSaltHex()
                val newHash = SecurityUtils.hashMemberPassword(cleanNew, newSalt)
                docRef.update(
                    mapOf(
                        "passSalt" to newSalt,
                        "passHash" to newHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val newSalt = SecurityUtils.generateSaltHex()
                val newHash = SecurityUtils.hashMemberPassword(cleanNew, newSalt)
                docRef.set(
                    mapOf(
                        "authUid" to uid,
                        "passSalt" to newSalt,
                        "passHash" to newHash,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyMemberLoginCredentials(
        identifier: String,
        secretInput: String,
        link: MemberLink,
        member: Member?,
        authHash: MemberAuthHash?,
        prefs: AppPreferencesStore
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanId = identifier.trim().removePrefix("@")
            val cleanSecret = secretInput.trim()
            if (cleanId.isBlank()) {
                return Result.failure(IllegalArgumentException("Enter your username or phone number."))
            }
            if (cleanSecret.isBlank()) {
                return Result.failure(IllegalArgumentException("Enter your individual password or invite code."))
            }

            val usernameMatches = cleanId.equals(link.username, ignoreCase = true) ||
                (member != null && cleanId.equals(member.username, ignoreCase = true))
            val phoneMatches = if (SecurityUtils.isValidPhoneDigits(cleanId) && member != null && member.phoneNumber.isNotBlank()) {
                SecurityUtils.normalizePhoneDigits(cleanId) == SecurityUtils.normalizePhoneDigits(member.phoneNumber)
            } else {
                false
            }
            if (!usernameMatches && !phoneMatches) {
                return Result.failure(IllegalArgumentException("Username or phone number does not match this member account."))
            }

            if (authHash != null && authHash.passHash.isNotBlank()) {
                when (val res = prefs.verifyMemberPasswordRateLimited(uid, cleanSecret, authHash.passSalt, authHash.passHash)) {
                    PinVerifyResult.Valid -> return Result.success(Unit)
                    is PinVerifyResult.Invalid -> return Result.failure(
                        IllegalArgumentException("Incorrect password (${res.remainingAttempts} attempts remaining).")
                    )
                    is PinVerifyResult.Locked -> return Result.failure(
                        IllegalArgumentException("Too many attempts. Locked for ${res.secondsRemaining}s.")
                    )
                    PinVerifyResult.NotConfigured -> Unit
                }
            }

            // Fallback for invited members logging in with invite code or admin-supplied initial password
            if (link.inviteCode.isNotBlank()) {
                if (cleanSecret.equals(link.inviteCode, ignoreCase = true)) {
                    return Result.success(Unit)
                }
                val inviteSnap = db.collection("invites").document(link.inviteCode).get().await()
                val invite = inviteSnap.toObject(Invite::class.java)
                if (invite != null && invite.initialPassHash.isNotBlank() &&
                    SecurityUtils.hashMemberPassword(cleanSecret, invite.initialPassSalt) == invite.initialPassHash
                ) {
                    return Result.success(Unit)
                }
                return Result.failure(IllegalArgumentException("Invalid password or invite code for this account."))
            }

            // First-time individual password enrollment for existing active legacy member without a stored hash yet
            if (cleanSecret.length < 4) {
                return Result.failure(IllegalArgumentException("Password must be at least 4 characters."))
            }
            saveMemberPasswordHash(currentPassword = null, newPassword = cleanSecret)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
