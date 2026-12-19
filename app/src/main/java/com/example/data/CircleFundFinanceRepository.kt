package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CircleFundFinanceRepository(
    private val base: CircleFundRepository
) {
    private val db = base.db

    fun observeCycles(uid: String): Flow<List<Cycle>> =
        base.safeObserveList(
            uid,
            "cycles",
            db.collection("cycles")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Cycle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeRounds(uid: String): Flow<List<Round>> =
        base.safeObserveList(
            uid,
            "rounds",
            db.collection("rounds")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Round::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeContributions(uid: String): Flow<List<Contribution>> =
        base.safeObserveList(
            uid,
            "contributions",
            db.collection("contributions")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Contribution::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeDevFundExpenses(uid: String): Flow<List<DevFundExpense>> =
        base.safeObserveList(
            uid,
            "dev_fund_expenses",
            db.collection("dev_fund_expenses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(DevFundExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeRules(uid: String): Flow<List<RulesDoc>> =
        base.safeObserveList(
            uid,
            "rules_docs",
            db.collection("rules_docs")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(RulesDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeVotes(uid: String): Flow<List<Vote>> =
        base.safeObserveList(
            uid,
            "votes",
            db.collection("votes")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Vote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeAnnouncements(uid: String): Flow<List<Announcement>> =
        base.safeObserveList(
            uid,
            "announcements",
            db.collection("announcements")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> =
        base.safeObserveList(
            uid,
            "notifications",
            db.collection("notifications")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeChatMessages(uid: String): Flow<List<ChatMessage>> =
        base.safeObserveList(
            uid,
            "chat_messages",
            db.collection("chat_messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> =
        base.safeObserveList(
            uid,
            "audit_logs",
            db.collection("audit_logs")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observeCorrections(uid: String): Flow<List<CorrectionRecord>> =
        base.safeObserveList(
            uid,
            "corrections",
            db.collection("corrections")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { it.toObjects(CorrectionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    suspend fun createRound(
        cycleId: String,
        roundNumber: Long,
        roundName: String,
        roundType: RoundType,
        recipient: Member?,
        targetAmount: Long,
        perMemberTarget: Long,
        notes: String,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "rounds"
        return try {
            val uid = base.requireUserId()
            require(roundName.trim().length >= 2) { "Round name too short." }
            require(targetAmount >= 0L) { "Target amount must be non-negative." }

            val roundId = "round_${cycleId}_${roundNumber}_${UUID.randomUUID().toString().take(4)}"
            val uids = memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.set(
                db.collection("rounds").document(roundId),
                mapOf(
                    "cycleId" to cycleId,
                    "roundNumber" to roundNumber,
                    "roundName" to roundName.trim(),
                    "roundType" to roundType.name,
                    "recipientMemberId" to (recipient?.id ?: "group_dev_fund"),
                    "recipientAuthUid" to (recipient?.authUid ?: uid),
                    "recipientName" to (recipient?.fullName ?: "GROUP DEVELOPMENT FUND"),
                    "targetAmount" to targetAmount,
                    "perMemberTarget" to perMemberTarget,
                    "amountCollected" to 0L,
                    "status" to RoundStatus.ACTIVE.name,
                    "historicalBaseline" to false,
                    "startDateLabel" to SecurityUtils.todayLabel(),
                    "completionDateLabel" to "",
                    "notes" to notes.trim().take(400),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to (base.auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "ROUND_CREATED",
                    "entityType" to "ROUND",
                    "entityId" to roundId,
                    "previousValue" to "",
                    "newValue" to "${roundName.trim()} (Target ${SecurityUtils.formatTsh(targetAmount)})",
                    "reason" to "Admin created contribution round",
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoundConfig(round: Round, newTarget: Long, newStatus: RoundStatus, notes: String): Result<Unit> {
        val path = "rounds/${round.id}"
        return try {
            val uid = base.requireUserId()
            require(newTarget >= 0L) { "Target amount cannot be negative." }
            val updates = mutableMapOf<String, Any>(
                "targetAmount" to newTarget,
                "status" to newStatus.name,
                "notes" to notes.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus == RoundStatus.COMPLETED && round.completionDateLabel.isBlank()) {
                updates["completionDateLabel"] = SecurityUtils.todayLabel()
            }
            val batch = db.batch()
            batch.update(db.collection("rounds").document(round.id), updates)
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to (base.auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "ROUND_UPDATED",
                    "entityType" to "ROUND",
                    "entityId" to round.id,
                    "previousValue" to "${round.status} / ${SecurityUtils.formatTsh(round.targetAmount)}",
                    "newValue" to "${newStatus.name} / ${SecurityUtils.formatTsh(newTarget)}",
                    "reason" to "Admin updated round configuration",
                    "memberUids" to round.memberUids.ifEmpty { listOf(uid) },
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

    suspend fun syncRound4DevelopmentFundConfig(round4: Round, members: List<Member>): Result<Unit> {
        val path = "rounds/${round4.id}"
        return try {
            val uid = base.requireUserId()
            if (round4.historicalBaseline || round4.status == RoundStatus.ARCHIVED.name) {
                return Result.success(Unit)
            }
            val registeredCount = DevelopmentFundCalculator.registeredMembers(members).size
            val perMember = DevelopmentFundCalculator.effectivePerMemberTarget(round4)
            val expectedTarget = DevelopmentFundCalculator.expectedTotal(registeredCount, perMember)
            val expectedNotes = "$registeredCount registered members x ${SecurityUtils.formatTsh(perMember)} = ${SecurityUtils.formatTsh(expectedTarget)} Group Development Fund."

            if (round4.perMemberTarget == perMember &&
                round4.targetAmount == expectedTarget &&
                round4.notes == expectedNotes
            ) {
                return Result.success(Unit)
            }

            val batch = db.batch()
            batch.update(
                db.collection("rounds").document(round4.id),
                mapOf(
                    "perMemberTarget" to perMember,
                    "targetAmount" to expectedTarget,
                    "notes" to expectedNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to "BEATUS JOHN",
                    "action" to "ROUND_4_DEV_FUND_SYNCED",
                    "entityType" to "ROUND",
                    "entityId" to round4.id,
                    "previousValue" to "${SecurityUtils.formatTsh(round4.perMemberTarget)} / ${SecurityUtils.formatTsh(round4.targetAmount)}",
                    "newValue" to "$registeredCount x ${SecurityUtils.formatTsh(perMember)} = ${SecurityUtils.formatTsh(expectedTarget)}",
                    "reason" to "Round 4 Group Development Fund updated to TSh 50,000 per registered member",
                    "memberUids" to round4.memberUids.ifEmpty { listOf(uid) },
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

    suspend fun createContribution(
        round: Round,
        contributor: Member,
        amount: Long,
        paymentMethod: String,
        referenceNote: String,
        evidenceBase64: String?,
        actorName: String,
        memberUids: List<String>
    ): Result<String> {
        val path = "contributions"
        return try {
            val uid = base.requireUserId()
            require(amount > 0L) { "Amount must be greater than zero." }
            require(round.status != RoundStatus.ARCHIVED.name) { "Cannot record contributions in an archived round." }
            if (round.isDevelopmentFund() && round.roundNumber == 4L) {
                require(amount == DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH) {
                    "Round 4 Group Development Fund contribution must be exactly ${SecurityUtils.formatTsh(DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH)} per member."
                }
            }
            val contribId = "contrib_${UUID.randomUUID().toString().take(10)}"
            val receiptCode = "CF-${contribId.takeLast(6).uppercase()}"
            val uids = memberUids.ifEmpty { listOf(uid) }

            val payload = mutableMapOf<String, Any?>(
                "cycleId" to round.cycleId,
                "roundId" to round.id,
                "roundName" to round.roundName,
                "contributorMemberId" to contributor.id,
                "contributorUid" to contributor.authUid,
                "contributorName" to contributor.fullName,
                "recipientMemberId" to round.recipientMemberId,
                "recipientUid" to round.recipientAuthUid,
                "recipientName" to round.recipientName,
                "amount" to amount,
                "paymentMethod" to paymentMethod.take(40),
                "referenceNote" to referenceNote.trim().take(300),
                "evidenceBase64" to evidenceBase64,
                "status" to ContributionStatus.PENDING_SIGNATURE.name,
                "historicalBaseline" to false,
                "contributorSigned" to false,
                "contributorSignStatement" to "",
                "contributorSignatureHash" to "",
                "contributorSignatureStrokes" to "",
                "contributorSignedAtLabel" to "",
                "adminVerified" to false,
                "adminVerifierUid" to "",
                "adminVerifierName" to "",
                "adminVerifiedAtLabel" to "",
                "rejectionReason" to "",
                "recipientConfirmed" to false,
                "recipientConfirmerUid" to "",
                "recipientConfirmStatement" to "",
                "recipientConfirmedAtLabel" to "",
                "receiptCode" to receiptCode,
                "createdByUid" to uid,
                "memberUids" to uids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(db.collection("contributions").document(contribId), payload)
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "New Contribution Recorded",
                    "message" to "${contributor.fullName} recorded ${SecurityUtils.formatTsh(amount)} for ${round.roundName}. Signature requested.",
                    "type" to "SIGNATURE_REQUEST",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "CONTRIBUTION_CREATED",
                    "entityType" to "CONTRIBUTION",
                    "entityId" to contribId,
                    "previousValue" to "",
                    "newValue" to "${contributor.fullName} -> ${round.recipientName}: ${SecurityUtils.formatTsh(amount)}",
                    "reason" to "Contribution recorded (Step 1)",
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(contribId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun signContribution(
        contribution: Contribution,
        statement: String,
        strokesData: String,
        evidenceBase64: String?
    ): Result<Unit> {
        val path = "contributions/${contribution.id}"
        return try {
            val uid = base.requireUserId()
            check(contribution.contributorUid == uid) { "You can only sign your own contribution." }
            check(!contribution.contributorSigned) { "Contribution is already signed." }

            val nowStr = SecurityUtils.nowLabel()
            val sigHash = SecurityUtils.sha256Hex("${contribution.id}|$uid|${contribution.amount}|$nowStr|$statement")
            val updates = mutableMapOf<String, Any>(
                "status" to ContributionStatus.SIGNED_BY_CONTRIBUTOR.name,
                "contributorSigned" to true,
                "contributorSignStatement" to statement.take(200),
                "contributorSignatureHash" to sigHash,
                "contributorSignatureStrokes" to strokesData.take(12000),
                "contributorSignedAtLabel" to nowStr,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!evidenceBase64.isNullOrBlank()) {
                updates["evidenceBase64"] = evidenceBase64
            }

            val contribUids = contribution.memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.update(db.collection("contributions").document(contribution.id), updates)
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "Contribution Signed",
                    "message" to "${contribution.contributorName} signed ${SecurityUtils.formatTsh(contribution.amount)}. Ready for Admin verification.",
                    "type" to "ADMIN_VERIFY_REQUEST",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to contribUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to contribution.contributorName,
                    "action" to "CONTRIBUTOR_SIGNED",
                    "entityType" to "CONTRIBUTION",
                    "entityId" to contribution.id,
                    "previousValue" to contribution.status,
                    "newValue" to "SIGNED_BY_CONTRIBUTOR ($sigHash)",
                    "reason" to statement.take(300),
                    "memberUids" to contribUids,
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

    suspend fun verifyOrRejectContribution(
        contribution: Contribution,
        approve: Boolean,
        verifierName: String,
        rejectionReason: String
    ): Result<Unit> {
        val path = "contributions/${contribution.id}"
        return try {
            val uid = base.requireUserId()
            check(!contribution.adminVerified || !approve) { "Already verified by administrator." }
            check(
                contribution.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name ||
                    contribution.status == ContributionStatus.DISPUTED.name
            ) { "Only signed or disputed contributions can be verified or rejected." }
            if (!approve) {
                require(rejectionReason.trim().length >= 3) { "A rejection reason (min 3 characters) is required." }
            }
            val contribUids = contribution.memberUids.ifEmpty { listOf(uid) }
            val nowStr = SecurityUtils.nowLabel()
            val newStatus = if (approve) ContributionStatus.ADMIN_VERIFIED.name else ContributionStatus.REJECTED.name

            val batch = db.batch()
            batch.update(
                db.collection("contributions").document(contribution.id),
                mapOf(
                    "status" to newStatus,
                    "adminVerified" to approve,
                    "adminVerifierUid" to uid,
                    "adminVerifierName" to verifierName,
                    "adminVerifiedAtLabel" to nowStr,
                    "rejectionReason" to if (approve) "" else rejectionReason.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to if (approve) "Payment Verified by Admin" else "Payment Verification Rejected",
                    "message" to if (approve) {
                        "${SecurityUtils.formatTsh(contribution.amount)} from ${contribution.contributorName} is verified. ${contribution.recipientName}, please confirm receipt."
                    } else {
                        "Contribution ${contribution.receiptCode} rejected: ${rejectionReason.trim()}"
                    },
                    "type" to if (approve) "RECIPIENT_CONFIRM_REQUEST" else "VERIFICATION_REJECTED",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to contribUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to verifierName,
                    "action" to if (approve) "ADMIN_VERIFIED" else "ADMIN_REJECTED",
                    "entityType" to "CONTRIBUTION",
                    "entityId" to contribution.id,
                    "previousValue" to contribution.status,
                    "newValue" to newStatus,
                    "reason" to (if (approve) "Administrator verified contribution" else rejectionReason.trim()),
                    "memberUids" to contribUids,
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

    suspend fun confirmRecipientReceipt(
        contribution: Contribution,
        round: Round?,
        statement: String,
        confirmerName: String
    ): Result<Unit> {
        val path = "contributions/${contribution.id}"
        return try {
            val uid = base.requireUserId()
            check(!contribution.recipientConfirmed) { "Receipt already acknowledged." }
            check(contribution.status == ContributionStatus.ADMIN_VERIFIED.name) { "Contribution must be Admin Verified first." }
            val nowStr = SecurityUtils.nowLabel()
            val contribUids = contribution.memberUids.ifEmpty { listOf(uid) }

            val batch = db.batch()
            batch.update(
                db.collection("contributions").document(contribution.id),
                mapOf(
                    "status" to ContributionStatus.COMPLETED.name,
                    "recipientConfirmed" to true,
                    "recipientConfirmerUid" to uid,
                    "recipientConfirmStatement" to statement.take(200),
                    "recipientConfirmedAtLabel" to nowStr,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (round != null && round.status != RoundStatus.ARCHIVED.name) {
                val projectedCollected = round.amountCollected + contribution.amount
                val roundUpdates = mutableMapOf<String, Any>(
                    "amountCollected" to FieldValue.increment(contribution.amount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (round.targetAmount > 0L && projectedCollected >= round.targetAmount) {
                    roundUpdates["status"] = RoundStatus.COMPLETED.name
                    roundUpdates["completionDateLabel"] = SecurityUtils.todayLabel()
                }
                batch.update(db.collection("rounds").document(round.id), roundUpdates)
            }

            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "Transaction Completed",
                    "message" to "$confirmerName confirmed receipt of ${SecurityUtils.formatTsh(contribution.amount)} (${contribution.receiptCode}).",
                    "type" to "TRANSACTION_COMPLETED",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to contribUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to confirmerName,
                    "action" to "RECIPIENT_CONFIRMED_COMPLETED",
                    "entityType" to "CONTRIBUTION",
                    "entityId" to contribution.id,
                    "previousValue" to contribution.status,
                    "newValue" to "COMPLETED",
                    "reason" to statement.take(300),
                    "memberUids" to contribUids,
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

    suspend fun disputeContribution(contribution: Contribution, actorName: String, reason: String): Result<Unit> {
        val path = "contributions/${contribution.id}"
        return try {
            val uid = base.requireUserId()
            check(
                contribution.status != ContributionStatus.COMPLETED.name &&
                    contribution.status != ContributionStatus.REJECTED.name
            ) { "Completed or rejected contributions cannot be disputed directly; use a linked correction record." }
            require(reason.trim().length >= 3) { "Dispute reason required (min 3 characters)." }
            val contribUids = contribution.memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.update(
                db.collection("contributions").document(contribution.id),
                mapOf(
                    "status" to ContributionStatus.DISPUTED.name,
                    "rejectionReason" to reason.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "CONTRIBUTION_DISPUTED",
                    "entityType" to "CONTRIBUTION",
                    "entityId" to contribution.id,
                    "previousValue" to contribution.status,
                    "newValue" to "DISPUTED",
                    "reason" to reason.trim().take(300),
                    "memberUids" to contribUids,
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

    suspend fun createLinkedCorrection(
        original: Contribution,
        correctedAmount: Long,
        reason: String,
        actorName: String
    ): Result<Unit> {
        val path = "corrections"
        return try {
            val uid = base.requireUserId()
            require(correctedAmount > 0L) { "Corrected amount must be positive." }
            require(reason.trim().length >= 3) { "Reason is required." }
            val origUids = original.memberUids.ifEmpty { listOf(uid) }
            val corrId = "corr_${UUID.randomUUID().toString().take(8)}"
            val batch = db.batch()
            batch.set(
                db.collection("corrections").document(corrId),
                mapOf(
                    "originalContributionId" to original.id,
                    "reason" to reason.trim().take(300),
                    "previousAmount" to original.amount,
                    "correctedAmount" to correctedAmount,
                    "createdByUid" to uid,
                    "createdByName" to actorName,
                    "memberUids" to origUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "LINKED_CORRECTION_CREATED",
                    "entityType" to "CORRECTION",
                    "entityId" to corrId,
                    "previousValue" to "${original.id}: ${SecurityUtils.formatTsh(original.amount)}",
                    "newValue" to SecurityUtils.formatTsh(correctedAmount),
                    "reason" to reason.trim().take(300),
                    "memberUids" to origUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createDevFundExpense(
        cycleId: String,
        amount: Long,
        description: String,
        reason: String,
        evidenceBase64: String?,
        actorName: String,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "dev_fund_expenses"
        return try {
            val uid = base.requireUserId()
            require(amount > 0L) { "Amount must be positive." }
            require(description.trim().length >= 3) { "Description required." }
            require(reason.trim().length >= 3) { "Reason required." }
            val id = "exp_${UUID.randomUUID().toString().take(8)}"
            val uids = memberUids.ifEmpty { listOf(uid) }
            val payload = mutableMapOf<String, Any?>(
                "cycleId" to cycleId,
                "amount" to amount,
                "description" to description.trim().take(200),
                "reason" to reason.trim().take(300),
                "evidenceBase64" to evidenceBase64,
                "status" to ExpenseStatus.PENDING_APPROVAL.name,
                "approvedByUids" to listOf(uid),
                "requestedByUid" to uid,
                "requestedByName" to actorName,
                "memberUids" to uids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(db.collection("dev_fund_expenses").document(id), payload)
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "Development Fund Expenditure Proposed",
                    "message" to "$actorName proposed ${SecurityUtils.formatTsh(amount)}: ${description.trim()}",
                    "type" to "DEV_FUND_UPDATE",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveDevFundExpense(expense: DevFundExpense, activeMemberCount: Int, actorName: String): Result<Unit> {
        val path = "dev_fund_expenses/${expense.id}"
        return try {
            val uid = base.requireUserId()
            check(expense.status == ExpenseStatus.PENDING_APPROVAL.name) { "This expenditure is no longer pending approval." }
            if (uid in expense.approvedByUids) return Result.success(Unit)
            val updatedApprovals = (expense.approvedByUids + uid).distinct()
            val quorumBase = maxOf(activeMemberCount, expense.memberUids.size).coerceAtLeast(1)
            val majority = (quorumBase / 2) + 1
            val newStatus = if (updatedApprovals.size >= majority) ExpenseStatus.APPROVED.name else ExpenseStatus.PENDING_APPROVAL.name
            val expUids = expense.memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.update(
                db.collection("dev_fund_expenses").document(expense.id),
                mapOf(
                    "approvedByUids" to updatedApprovals,
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "DEV_FUND_EXPENSE_APPROVAL",
                    "entityType" to "DEV_FUND_EXPENSE",
                    "entityId" to expense.id,
                    "previousValue" to expense.status,
                    "newValue" to "$newStatus (${updatedApprovals.size} approvals)",
                    "reason" to expense.reason,
                    "memberUids" to expUids,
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

    suspend fun closeAndArchiveCycle(cycle: Cycle, memberUids: List<String>): Result<Unit> {
        val path = "cycles/${cycle.id}"
        return try {
            val uid = base.requireUserId()
            val uids = memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.update(
                db.collection("cycles").document(cycle.id),
                mapOf("status" to CycleStatus.ARCHIVED.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("group_meta").document("circle_fund"),
                mapOf("groupStatus" to GroupStatus.WAITING_FOR_FUNDS.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to (base.auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"),
                    "action" to "CYCLE_ARCHIVED",
                    "entityType" to "CYCLE",
                    "entityId" to cycle.id,
                    "previousValue" to cycle.status,
                    "newValue" to "ARCHIVED (Group paused / waiting for funds)",
                    "reason" to "Cycle completed and archived by administrator",
                    "memberUids" to uids,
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

    suspend fun toggleCycleReadiness(cycle: Cycle, memberId: String): Result<Unit> {
        val path = "cycles/${cycle.id}"
        return try {
            base.requireUserId()
            check(cycle.status != CycleStatus.ARCHIVED.name) { "Cannot update readiness on an archived cycle." }
            val updated = if (memberId in cycle.readinessMemberIds) {
                cycle.readinessMemberIds - memberId
            } else {
                (cycle.readinessMemberIds + memberId).distinct()
            }
            db.collection("cycles").document(cycle.id).update(
                mapOf("readinessMemberIds" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun openNewCycle(
        nextCycleNumber: Long,
        title: String,
        perMemberAmount: Long,
        devFundPerMember: Long,
        members: List<Member>,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "cycles"
        return try {
            val uid = base.requireUserId()
            val cleanTitle = title.trim().ifBlank { "Cycle $nextCycleNumber" }
            require(cleanTitle.length >= 2) { "Cycle title must be at least 2 characters." }
            require(perMemberAmount > 0L) { "Per-member contribution must be greater than zero." }
            require(devFundPerMember > 0L) { "Development Fund contribution must be greater than zero." }
            val uids = memberUids.ifEmpty { listOf(uid) }
            val activeMembers = MemberOrder.sortedFoundingFirst(
                members.filter { it.status == AccountStatus.ACTIVE.name }
            )
            require(activeMembers.isNotEmpty()) { "At least one active member is required to open a new cycle." }
            val cycleId = "cycle_${nextCycleNumber}_${UUID.randomUUID().toString().take(4)}"
            val today = SecurityUtils.todayLabel()

            val totalRounds = (activeMembers.size + 1).toLong()
            val setOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            setOps += db.collection("cycles").document(cycleId) to mapOf(
                "cycleNumber" to nextCycleNumber,
                "title" to cleanTitle.take(80),
                "status" to CycleStatus.ACTIVE.name,
                "roundCount" to totalRounds,
                "readinessMemberIds" to emptyList<String>(),
                "notes" to "New cycle opened after group readiness agreement.",
                "memberUids" to uids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            activeMembers.forEachIndexed { idx, m ->
                val rNum = (idx + 1).toLong()
                val rId = "round_${cycleId}_$rNum"
                setOps += db.collection("rounds").document(rId) to mapOf(
                    "cycleId" to cycleId,
                    "roundNumber" to rNum,
                    "roundName" to "Round $rNum — ${m.fullName}",
                    "roundType" to RoundType.MEMBER_PAYOUT.name,
                    "recipientMemberId" to m.id,
                    "recipientAuthUid" to m.authUid,
                    "recipientName" to m.fullName,
                    "targetAmount" to perMemberAmount * activeMembers.size,
                    "perMemberTarget" to perMemberAmount,
                    "amountCollected" to 0L,
                    "status" to if (idx == 0) RoundStatus.ACTIVE.name else RoundStatus.UPCOMING.name,
                    "historicalBaseline" to false,
                    "startDateLabel" to if (idx == 0) today else "",
                    "completionDateLabel" to "",
                    "notes" to "Cycle $nextCycleNumber recipient payout round",
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }

            // Final round = Group Development Fund
            val devRoundNum = (activeMembers.size + 1).toLong()
            val effectiveDevPerMember = if (devRoundNum == 4L) {
                DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH
            } else {
                devFundPerMember.coerceAtLeast(DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH)
            }
            val devTargetAmount = DevelopmentFundCalculator.expectedTotal(activeMembers.size, effectiveDevPerMember)
            setOps += db.collection("rounds").document("round_${cycleId}_$devRoundNum") to mapOf(
                "cycleId" to cycleId,
                "roundNumber" to devRoundNum,
                "roundName" to "Round $devRoundNum — GROUP DEVELOPMENT FUND",
                "roundType" to RoundType.DEVELOPMENT_FUND.name,
                "recipientMemberId" to DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
                "recipientAuthUid" to uid,
                "recipientName" to "GROUP DEVELOPMENT FUND",
                "targetAmount" to devTargetAmount,
                "perMemberTarget" to effectiveDevPerMember,
                "amountCollected" to 0L,
                "status" to RoundStatus.UPCOMING.name,
                "historicalBaseline" to false,
                "startDateLabel" to "",
                "completionDateLabel" to "",
                "notes" to "${activeMembers.size} registered members x ${SecurityUtils.formatTsh(effectiveDevPerMember)} = ${SecurityUtils.formatTsh(devTargetAmount)} Group Development Fund.",
                "memberUids" to uids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Commit cycle + rounds in rule-safe chunks so larger groups never hit batch rule-call limits
            for (chunk in CircleFundRepository.chunkBootstrapWrites(setOps, CircleFundRepository.MAX_RULE_SAFE_BATCH_WRITES)) {
                val b = db.batch()
                chunk.forEach { (ref, data) -> b.set(ref, data) }
                b.commit().await()
            }

            val finalBatch = db.batch()
            finalBatch.update(
                db.collection("group_meta").document("circle_fund"),
                mapOf(
                    "activeCycleId" to cycleId,
                    "groupStatus" to GroupStatus.ACTIVE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            finalBatch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "New Cycle Opened",
                    "message" to "$cleanTitle is now ACTIVE with $totalRounds rounds.",
                    "type" to "NEW_CYCLE",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeRules(rulesDoc: RulesDoc, memberName: String): Result<Unit> {
        val path = "rules_docs/${rulesDoc.id}"
        return try {
            val uid = base.requireUserId()
            if (uid in rulesDoc.acceptedMemberUids) return Result.success(Unit)
            val newUids = (rulesDoc.acceptedMemberUids + uid).distinct()
            val newRecords = (rulesDoc.acceptanceRecords + "$memberName (${SecurityUtils.nowLabel()})").distinct()
            db.collection("rules_docs").document(rulesDoc.id).update(
                mapOf(
                    "acceptedMemberUids" to newUids,
                    "acceptanceRecords" to newRecords,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishNewRulesVersion(
        nextVersion: Long,
        title: String,
        rulesEn: List<String>,
        rulesSw: List<String>,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "rules_docs"
        return try {
            val uid = base.requireUserId()
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.length >= 2) { "Rules title must be at least 2 characters." }
            require(rulesEn.isNotEmpty() && rulesSw.isNotEmpty()) { "Include at least one rule in English and Kiswahili." }
            val publisherName = base.auth.currentUser?.displayName?.ifBlank { null } ?: "BEATUS JOHN"
            val uids = memberUids.ifEmpty { listOf(uid) }
            val docId = "rules_v$nextVersion"
            db.collection("rules_docs").document(docId).set(
                mapOf(
                    "versionNumber" to nextVersion,
                    "title" to cleanTitle,
                    "rulesEn" to rulesEn.take(30),
                    "rulesSw" to rulesSw.take(30),
                    "acceptedMemberUids" to listOf(uid),
                    "acceptanceRecords" to listOf("$publisherName (${SecurityUtils.nowLabel()})"),
                    "updatedByName" to publisherName,
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createVote(
        title: String,
        description: String,
        category: VoteCategory,
        creatorName: String,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "votes"
        return try {
            val uid = base.requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanDesc = description.trim().take(400)
            require(cleanTitle.length >= 3) { "Proposal title must be at least 3 characters." }
            require(cleanDesc.length >= 3) { "Proposal details must be at least 3 characters." }
            val uids = memberUids.ifEmpty { listOf(uid) }
            val voteId = "vote_${UUID.randomUUID().toString().take(8)}"
            val batch = db.batch()
            batch.set(
                db.collection("votes").document(voteId),
                mapOf(
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "category" to category.name,
                    "status" to VoteStatus.OPEN.name,
                    "yesUids" to emptyList<String>(),
                    "noUids" to emptyList<String>(),
                    "abstainUids" to emptyList<String>(),
                    "createdByUid" to uid,
                    "createdByName" to creatorName,
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "New Group Vote Open",
                    "message" to cleanTitle,
                    "type" to "NEW_VOTE",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun castVote(vote: Vote, choice: String): Result<Unit> {
        val path = "votes/${vote.id}"
        return try {
            val uid = base.requireUserId()
            check(vote.status == VoteStatus.OPEN.name) { "This vote is already closed." }
            val yes = (vote.yesUids - uid).toMutableList()
            val no = (vote.noUids - uid).toMutableList()
            val abstain = (vote.abstainUids - uid).toMutableList()
            when (choice) {
                "YES" -> yes.add(uid)
                "NO" -> no.add(uid)
                else -> abstain.add(uid)
            }
            db.collection("votes").document(vote.id).update(
                mapOf(
                    "yesUids" to yes.distinct(),
                    "noUids" to no.distinct(),
                    "abstainUids" to abstain.distinct(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finalizeVote(vote: Vote, newStatus: VoteStatus, actorName: String): Result<Unit> {
        val path = "votes/${vote.id}"
        return try {
            val uid = base.requireUserId()
            require(newStatus != VoteStatus.OPEN) { "Choose PASSED, REJECTED, or CLOSED to finalize vote." }
            val uids = vote.memberUids.ifEmpty { listOf(uid) }
            val batch = db.batch()
            batch.update(
                db.collection("votes").document(vote.id),
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "Vote Finalized: ${newStatus.name}",
                    "message" to "${vote.title} was finalized as ${newStatus.name} by $actorName (YES ${vote.yesUids.size} / NO ${vote.noUids.size}).",
                    "type" to "VOTE_FINALIZED",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "VOTE_FINALIZED",
                    "entityType" to "VOTE",
                    "entityId" to vote.id,
                    "previousValue" to vote.status,
                    "newValue" to newStatus.name,
                    "reason" to "YES=${vote.yesUids.size}, NO=${vote.noUids.size}, ABSTAIN=${vote.abstainUids.size}",
                    "memberUids" to uids,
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

    suspend fun postAnnouncement(title: String, body: String, authorName: String, memberUids: List<String>): Result<Unit> {
        val path = "announcements"
        return try {
            val uid = base.requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanBody = body.trim().take(1000)
            require(cleanTitle.length >= 2) { "Announcement title must be at least 2 characters." }
            require(cleanBody.length >= 2) { "Announcement message must be at least 2 characters." }
            val uids = memberUids.ifEmpty { listOf(uid) }
            val annId = "ann_${UUID.randomUUID().toString().take(8)}"
            val batch = db.batch()
            batch.set(
                db.collection("announcements").document(annId),
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "authorUid" to uid,
                    "authorName" to authorName,
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("notif_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "title" to "Group Announcement: ${cleanTitle.take(60)}",
                    "message" to cleanBody.take(300),
                    "type" to "ANNOUNCEMENT",
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(text: String, senderName: String, memberUids: List<String>): Result<Unit> {
        val path = "chat_messages"
        return try {
            val uid = base.requireUserId()
            val clean = text.trim()
            require(clean.isNotEmpty()) { "Message cannot be empty." }
            val uids = memberUids.ifEmpty { listOf(uid) }
            val msgId = "msg_${UUID.randomUUID().toString().take(10)}"
            db.collection("chat_messages").document(msgId).set(
                mapOf(
                    "senderUid" to uid,
                    "senderName" to senderName,
                    "text" to clean.take(1000),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notification: NotificationItem): Result<Unit> {
        val path = "notifications/${notification.id}"
        return try {
            val uid = base.requireUserId()
            if (uid in notification.readByUids) return Result.success(Unit)
            db.collection("notifications").document(notification.id).update(
                mapOf(
                    "readByUids" to (notification.readByUids + uid).distinct(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendCustomNotification(
        title: String,
        message: String,
        type: String,
        actorName: String,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "notifications"
        return try {
            val uid = base.requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanMessage = message.trim().take(400)
            require(cleanTitle.length >= 2) { "Notification title is required." }
            require(cleanMessage.length >= 2) { "Notification message is required." }
            val uids = memberUids.ifEmpty { listOf(uid) }
            val notifId = "notif_${UUID.randomUUID().toString().take(8)}"
            val batch = db.batch()
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "title" to cleanTitle,
                    "message" to cleanMessage,
                    "type" to type.take(60).ifBlank { "ADMIN_ALERT" },
                    "actorUid" to uid,
                    "readByUids" to listOf(uid),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document("audit_${UUID.randomUUID().toString().take(8)}"),
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "ADMIN_NOTIFICATION_SENT",
                    "entityType" to "NOTIFICATION",
                    "entityId" to notifId,
                    "previousValue" to "",
                    "newValue" to cleanTitle,
                    "reason" to cleanMessage.take(300),
                    "memberUids" to uids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDistributionUrl(url: String): Result<Unit> {
        val path = "group_meta/circle_fund"
        return try {
            base.requireUserId()
            val clean = url.trim().take(400)
            require(SecurityUtils.isSafeDistributionUrl(clean)) {
                "Enter a valid http:// or https:// installation link."
            }
            db.collection("group_meta").document("circle_fund").update(
                mapOf(
                    "distributionUrl" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
