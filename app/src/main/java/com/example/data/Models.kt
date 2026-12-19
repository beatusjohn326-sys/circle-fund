package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(
        val message: String,
        val classified: ClassifiedFirestoreError? = null
    ) : UiState<Nothing>
}

enum class MemberRole {
    OWNER_ADMIN, ADMIN, MEMBER;
    fun isAdminPrivilege(): Boolean = this == OWNER_ADMIN || this == ADMIN
    fun displayLabel(): String = when (this) {
        OWNER_ADMIN -> "OWNER + ADMIN"
        ADMIN -> "ADMIN"
        MEMBER -> "MEMBER"
    }
    companion object {
        fun safe(raw: String): MemberRole = when (raw.trim().uppercase()) {
            "OWNER_ADMIN", "OWNER + ADMIN", "OWNER" -> OWNER_ADMIN
            "ADMIN" -> ADMIN
            else -> MEMBER
        }
    }
}

enum class AccountStatus { ACTIVE, PENDING_APPROVAL, REJECTED, DEACTIVATED;
    companion object {
        fun safe(raw: String): AccountStatus = entries.firstOrNull { it.name == raw } ?: PENDING_APPROVAL
    }
}

enum class GroupStatus { ACTIVE, PAUSED, WAITING_FOR_FUNDS;
    companion object {
        fun safe(raw: String): GroupStatus = entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CycleStatus { ACTIVE, PAUSED, WAITING_FOR_FUNDS, ARCHIVED;
    companion object {
        fun safe(raw: String): CycleStatus = entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class RoundType { MEMBER_PAYOUT, DEVELOPMENT_FUND;
    companion object {
        fun safe(raw: String): RoundType = entries.firstOrNull { it.name == raw } ?: MEMBER_PAYOUT
    }
}

enum class RoundStatus {
    UPCOMING,
    ACTIVE,
    WAITING_FOR_CONTRIBUTIONS,
    PENDING_VERIFICATION,
    COMPLETED,
    ARCHIVED;
    companion object {
        fun safe(raw: String): RoundStatus = entries.firstOrNull { it.name == raw } ?: UPCOMING
    }
}

enum class ContributionStatus {
    PENDING_SIGNATURE,
    SIGNED_BY_CONTRIBUTOR,
    ADMIN_VERIFIED,
    RECIPIENT_CONFIRMED,
    COMPLETED,
    REJECTED,
    DISPUTED;
    companion object {
        fun safe(raw: String): ContributionStatus = entries.firstOrNull { it.name == raw } ?: PENDING_SIGNATURE
    }
}

enum class ExpenseStatus { PENDING_APPROVAL, APPROVED, REJECTED;
    companion object {
        fun safe(raw: String): ExpenseStatus = entries.firstOrNull { it.name == raw } ?: PENDING_APPROVAL
    }
}

enum class VoteCategory { RULES, DEV_FUND, NEW_CYCLE, GENERAL;
    companion object {
        fun safe(raw: String): VoteCategory = entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class VoteStatus { OPEN, PASSED, REJECTED, CLOSED;
    companion object {
        fun safe(raw: String): VoteStatus = entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class GroupMeta(
    @DocumentId val id: String = "",
    val groupName: String = "CIRCLE FUND",
    val tagline: String = "Together We Grow.",
    val adminUid: String = "",
    val activeCycleId: String = "cycle_1",
    val groupStatus: String = GroupStatus.ACTIVE.name,
    val distributionUrl: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberLink(
    @DocumentId val id: String = "",
    val authUid: String = "",
    val memberId: String = "",
    val username: String = "",
    val role: String = MemberRole.MEMBER.name,
    val status: String = AccountStatus.PENDING_APPROVAL.name,
    val inviteCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val authUid: String = "",
    val fullName: String = "",
    val username: String = "",
    val phoneNumber: String = "",
    val inviteCode: String = "",
    val targetMemberId: String = "",
    val status: String = "PENDING_APPROVAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class LoginRoleMode { ADMIN, MEMBER }
enum class AdminIdentifierType { EMAIL, PHONE }

data class LoginSessionIntent(
    val mode: LoginRoleMode = LoginRoleMode.ADMIN,
    val adminIdentifierType: AdminIdentifierType = AdminIdentifierType.EMAIL,
    val identifier: String = "",
    val memberPasswordOrInvite: String = ""
)

@Keep
@IgnoreExtraProperties
data class Invite(
    @DocumentId val id: String = "",
    val memberId: String = "",
    val username: String = "",
    val fullName: String = "",
    val role: String = "MEMBER",
    val used: Boolean = false,
    val adminUid: String = "",
    val initialPassSalt: String = "",
    val initialPassHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberAuthHash(
    @DocumentId val id: String = "",
    val authUid: String = "",
    val passSalt: String = "",
    val passHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Member(
    @DocumentId val id: String = "",
    val fullName: String = "",
    val username: String = "",
    val phoneNumber: String = "",
    val role: String = MemberRole.MEMBER.name,
    val status: String = AccountStatus.ACTIVE.name,
    val authUid: String = "",
    val avatarEmoji: String = "",
    val avatarPhotoBase64: String? = null,
    val joinedDateLabel: String = "",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Cycle(
    @DocumentId val id: String = "",
    val cycleNumber: Long = 1L,
    val title: String = "",
    val status: String = CycleStatus.ACTIVE.name,
    val roundCount: Long = 4L,
    val readinessMemberIds: List<String> = emptyList(),
    val notes: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Round(
    @DocumentId val id: String = "",
    val cycleId: String = "",
    val roundNumber: Long = 1L,
    val roundName: String = "",
    val roundType: String = RoundType.MEMBER_PAYOUT.name,
    val recipientMemberId: String = "",
    val recipientAuthUid: String = "",
    val recipientName: String = "",
    val targetAmount: Long = 0L,
    val perMemberTarget: Long = 0L,
    val amountCollected: Long = 0L,
    val status: String = RoundStatus.UPCOMING.name,
    val historicalBaseline: Boolean = false,
    val startDateLabel: String = "",
    val completionDateLabel: String = "",
    val notes: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Contribution(
    @DocumentId val id: String = "",
    val cycleId: String = "",
    val roundId: String = "",
    val roundName: String = "",
    val contributorMemberId: String = "",
    val contributorUid: String = "",
    val contributorName: String = "",
    val recipientMemberId: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val amount: Long = 0L,
    val paymentMethod: String = "M-PESA",
    val referenceNote: String = "",
    val evidenceBase64: String? = null,
    val status: String = ContributionStatus.PENDING_SIGNATURE.name,
    val historicalBaseline: Boolean = false,
    val contributorSigned: Boolean = false,
    val contributorSignStatement: String = "",
    val contributorSignatureHash: String = "",
    val contributorSignatureStrokes: String = "",
    val contributorSignedAtLabel: String = "",
    val adminVerified: Boolean = false,
    val adminVerifierUid: String = "",
    val adminVerifierName: String = "",
    val adminVerifiedAtLabel: String = "",
    val rejectionReason: String = "",
    val recipientConfirmed: Boolean = false,
    val recipientConfirmerUid: String = "",
    val recipientConfirmStatement: String = "",
    val recipientConfirmedAtLabel: String = "",
    val receiptCode: String = "",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DevFundExpense(
    @DocumentId val id: String = "",
    val cycleId: String = "",
    val amount: Long = 0L,
    val description: String = "",
    val reason: String = "",
    val evidenceBase64: String? = null,
    val status: String = ExpenseStatus.PENDING_APPROVAL.name,
    val approvedByUids: List<String> = emptyList(),
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RulesDoc(
    @DocumentId val id: String = "",
    val versionNumber: Long = 1L,
    val title: String = "",
    val rulesEn: List<String> = emptyList(),
    val rulesSw: List<String> = emptyList(),
    val acceptedMemberUids: List<String> = emptyList(),
    val acceptanceRecords: List<String> = emptyList(),
    val updatedByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Vote(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = VoteCategory.GENERAL.name,
    val status: String = VoteStatus.OPEN.name,
    val yesUids: List<String> = emptyList(),
    val noUids: List<String> = emptyList(),
    val abstainUids: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "GENERAL",
    val actorUid: String = "",
    val readByUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val reason: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CorrectionRecord(
    @DocumentId val id: String = "",
    val originalContributionId: String = "",
    val reason: String = "",
    val previousAmount: Long = 0L,
    val correctedAmount: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class DevFundMemberStatus {
    VERIFIED,
    PAID,
    PENDING
}

data class DevFundMemberPaymentRow(
    val member: Member,
    val expectedAmount: Long,
    val status: DevFundMemberStatus,
    val contribution: Contribution?
)

data class DevFundSummary(
    val devRound: Round?,
    val registeredMemberCount: Int,
    val perMemberContribution: Long,
    val expectedTotal: Long,
    val verifiedCompletedAmount: Long,
    val adminVerifiedAwaitingLockAmount: Long,
    val verifiedTotalAmount: Long,
    val paidAwaitingAdminAmount: Long,
    val pendingAmount: Long,
    val remainingToExpected: Long,
    val allTimeVerifiedInflow: Long,
    val approvedSpent: Long,
    val netFundBalance: Long,
    val memberRows: List<DevFundMemberPaymentRow>
)

fun Contribution.isDevelopmentFund(): Boolean =
    recipientMemberId == DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID

fun Round.isDevelopmentFund(): Boolean =
    roundType == RoundType.DEVELOPMENT_FUND.name ||
        recipientMemberId == DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID

object DevelopmentFundCalculator {
    const val ROUND_4_PER_MEMBER_TSH: Long = 50_000L
    const val GROUP_DEV_FUND_RECIPIENT_ID: String = "group_dev_fund"

    fun registeredMembers(members: List<Member>): List<Member> =
        members.filter { it.status == AccountStatus.ACTIVE.name }

    fun effectivePerMemberTarget(round: Round?): Long = when {
        round == null -> ROUND_4_PER_MEMBER_TSH
        round.isDevelopmentFund() && round.roundNumber == 4L -> ROUND_4_PER_MEMBER_TSH
        round.perMemberTarget > 0L -> round.perMemberTarget
        else -> ROUND_4_PER_MEMBER_TSH
    }

    fun expectedTotal(registeredCount: Int, perMemberAmount: Long = ROUND_4_PER_MEMBER_TSH): Long =
        registeredCount.coerceAtLeast(0).toLong() * perMemberAmount.coerceAtLeast(0L)

    fun resolveMemberStatus(memberContributions: List<Contribution>): Pair<DevFundMemberStatus, Contribution?> {
        val valid = memberContributions.filter {
            it.status != ContributionStatus.REJECTED.name && it.status != ContributionStatus.DISPUTED.name
        }
        val completed = valid.firstOrNull { it.status == ContributionStatus.COMPLETED.name }
        if (completed != null) return DevFundMemberStatus.VERIFIED to completed

        val adminVerified = valid.firstOrNull { it.status == ContributionStatus.ADMIN_VERIFIED.name }
        if (adminVerified != null) return DevFundMemberStatus.VERIFIED to adminVerified

        val signedPaid = valid.firstOrNull { it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name }
        if (signedPaid != null) return DevFundMemberStatus.PAID to signedPaid

        val pendingSig = valid.firstOrNull { it.status == ContributionStatus.PENDING_SIGNATURE.name }
            ?: memberContributions.firstOrNull()
        return DevFundMemberStatus.PENDING to pendingSig
    }

    fun computeSummary(
        members: List<Member>,
        rounds: List<Round>,
        contributions: List<Contribution>,
        expenses: List<DevFundExpense>,
        activeCycleId: String? = null
    ): DevFundSummary {
        val registered = registeredMembers(members)
        val cycleRounds = if (activeCycleId.isNullOrBlank()) {
            rounds
        } else {
            rounds.filter { it.cycleId == activeCycleId }.ifEmpty { rounds }
        }
        val devRound = cycleRounds.firstOrNull { it.isDevelopmentFund() && it.roundNumber == 4L }
            ?: cycleRounds.lastOrNull { it.isDevelopmentFund() }
            ?: rounds.firstOrNull { it.isDevelopmentFund() && it.roundNumber == 4L }
            ?: rounds.lastOrNull { it.isDevelopmentFund() }

        val perMember = effectivePerMemberTarget(devRound)
        val expected = expectedTotal(registered.size, perMember)

        val allDevContribs = contributions.filter { it.isDevelopmentFund() }
        val roundContribs = when {
            devRound != null -> allDevContribs.filter {
                it.roundId == devRound.id || (it.roundId.isBlank() && it.cycleId == devRound.cycleId)
            }
            !activeCycleId.isNullOrBlank() -> allDevContribs.filter { it.cycleId == activeCycleId }
            else -> allDevContribs
        }

        val memberRows = registered.map { member ->
            val mine = roundContribs.filter { c ->
                c.contributorMemberId == member.id ||
                    (member.authUid.isNotBlank() && c.contributorUid == member.authUid)
            }
            val (status, latest) = resolveMemberStatus(mine)
            DevFundMemberPaymentRow(
                member = member,
                expectedAmount = perMember,
                status = status,
                contribution = latest
            )
        }

        val verifiedCompleted = roundContribs
            .filter { it.status == ContributionStatus.COMPLETED.name }
            .sumOf { it.amount }
        val adminVerifiedAwaitingLock = roundContribs
            .filter { it.status == ContributionStatus.ADMIN_VERIFIED.name }
            .sumOf { it.amount }
        val verifiedTotal = verifiedCompleted + adminVerifiedAwaitingLock
        val paidAwaitingAdmin = roundContribs
            .filter { it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name }
            .sumOf { it.amount }
        val pendingSig = roundContribs
            .filter { it.status == ContributionStatus.PENDING_SIGNATURE.name }
            .sumOf { it.amount }

        val remaining = (expected - verifiedTotal).coerceAtLeast(0L)
        val allTimeVerifiedIn = allDevContribs
            .filter { it.status == ContributionStatus.COMPLETED.name }
            .sumOf { it.amount }
        val approvedSpent = expenses
            .filter { it.status == ExpenseStatus.APPROVED.name }
            .sumOf { it.amount }
        val netBalance = (allTimeVerifiedIn - approvedSpent).coerceAtLeast(0L)

        return DevFundSummary(
            devRound = devRound,
            registeredMemberCount = registered.size,
            perMemberContribution = perMember,
            expectedTotal = expected,
            verifiedCompletedAmount = verifiedCompleted,
            adminVerifiedAwaitingLockAmount = adminVerifiedAwaitingLock,
            verifiedTotalAmount = verifiedTotal,
            paidAwaitingAdminAmount = paidAwaitingAdmin,
            pendingAmount = pendingSig,
            remainingToExpected = remaining,
            allTimeVerifiedInflow = allTimeVerifiedIn,
            approvedSpent = approvedSpent,
            netFundBalance = netBalance,
            memberRows = memberRows
        )
    }
}

object MemberOrder {
    private val foundingRank = mapOf(
        "member_melikiadi_migiro" to 1,
        "member_beatus_john" to 2,
        "member_mkama_magafu" to 3
    )

    private val foundingNameRank = mapOf(
        "MELIKIADI MIGIRO" to 1,
        "BEATUS JOHN" to 2,
        "MKAMA MAGAFU" to 3
    )

    fun rankFor(member: Member): Int =
        foundingRank[member.id]
            ?: foundingNameRank[member.fullName.trim().uppercase()]
            ?: 100

    fun sortedFoundingFirst(members: List<Member>): List<Member> =
        members.sortedWith(
            compareBy<Member> { rankFor(it) }
                .thenBy { it.fullName.uppercase() }
        )
}

