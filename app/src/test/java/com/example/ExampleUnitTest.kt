package com.example

import com.example.data.AccountStatus
import com.example.data.CircleFundRepository
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.DevFundExpense
import com.example.data.DevFundMemberStatus
import com.example.data.DevelopmentFundCalculator
import com.example.data.ExpenseStatus
import com.example.data.FirestoreErrorKind
import com.example.data.Member
import com.example.data.MemberRole
import com.example.data.OperationType
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.RoundType
import com.example.data.SecurityUtils
import com.example.data.classifyFirestoreErrorDetails
import com.example.data.isDevelopmentFund
import com.example.i18n.AppLanguage
import com.example.i18n.EnglishStrings
import com.example.i18n.SwahiliStrings
import com.example.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `currency formatting and initials follow Circle Fund conventions`() {
        assertEquals("TSh 300,000", SecurityUtils.formatTsh(300000L))
        assertEquals("TSh 50,000", SecurityUtils.formatTsh(50000L))
        assertEquals("TSh 150,000", SecurityUtils.formatTsh(150000L))
        assertEquals("BJ", SecurityUtils.initialsFor("BEATUS JOHN"))
        assertEquals("MM", SecurityUtils.initialsFor("MELIKIADI MIGIRO"))
        assertEquals("MM", SecurityUtils.initialsFor("MKAMA MAGAFU"))
    }

    @Test
    fun `sha256 hashing and salted pin hashing are deterministic and distinct`() {
        val h1 = SecurityUtils.hashPin("1234", "salt_a")
        val h2 = SecurityUtils.hashPin("1234", "salt_b")
        assertEquals(64, h1.length)
        assertNotEquals(h1, h2)
    }

    @Test
    fun `phone normalization aligns local 0-prefix and international Tanzania numbers`() {
        assertEquals("255700000002", SecurityUtils.normalizePhoneDigits("0700000002"))
        assertEquals("255700000002", SecurityUtils.normalizePhoneDigits("+255 700 000 002"))
        assertTrue(SecurityUtils.isValidPhoneDigits("+255 700 000 002"))
        assertFalse(SecurityUtils.isValidPhoneDigits("12345"))
    }

    @Test
    fun `pattern and member password hashing are order-sensitive and salted`() {
        val p1 = SecurityUtils.hashPattern(listOf(0, 1, 2, 5), "salt_x")
        val p2 = SecurityUtils.hashPattern(listOf(2, 1, 0, 5), "salt_x")
        val p3 = SecurityUtils.hashPattern(listOf(0, 1, 2, 5), "salt_y")
        assertEquals(64, p1.length)
        assertNotEquals(p1, p2)
        assertNotEquals(p1, p3)

        val pwd1 = SecurityUtils.hashMemberPassword("Circle@2026", "salt_1")
        val pwd2 = SecurityUtils.hashMemberPassword("Circle@2026", "salt_2")
        assertEquals(64, pwd1.length)
        assertNotEquals(pwd1, pwd2)
    }

    @Test
    fun `owner admin role preserves backward compatibility and official email matches`() {
        assertEquals("deeppulsejohn@gmail.com", CircleFundRepository.OFFICIAL_ADMIN_EMAIL)
        assertEquals(MemberRole.OWNER_ADMIN, MemberRole.safe("OWNER_ADMIN"))
        assertEquals(MemberRole.OWNER_ADMIN, MemberRole.safe("OWNER + ADMIN"))
        assertEquals(MemberRole.OWNER_ADMIN, MemberRole.safe("OWNER"))
        assertEquals(MemberRole.ADMIN, MemberRole.safe("ADMIN"))
        assertEquals(MemberRole.MEMBER, MemberRole.safe("MEMBER"))

        assertTrue(MemberRole.OWNER_ADMIN.isAdminPrivilege())
        assertTrue(MemberRole.ADMIN.isAdminPrivilege())
        assertFalse(MemberRole.MEMBER.isAdminPrivilege())
        assertEquals("OWNER + ADMIN", MemberRole.OWNER_ADMIN.displayLabel())
    }

    @Test
    fun `safe enum fallbacks and bilingual strings resolve cleanly`() {
        assertEquals(ContributionStatus.PENDING_SIGNATURE, ContributionStatus.safe("UNKNOWN"))
        assertEquals(RoundStatus.UPCOMING, RoundStatus.safe("UNKNOWN"))
        assertEquals(AccountStatus.PENDING_APPROVAL, AccountStatus.safe("UNKNOWN"))
        assertEquals(EnglishStrings, stringsFor(AppLanguage.EN))
        assertEquals(SwahiliStrings, stringsFor(AppLanguage.SW))
        assertTrue(SwahiliStrings.tagline.isNotBlank())
        assertTrue(EnglishStrings.deviceLockTitle.isNotBlank())
        assertTrue(SwahiliStrings.deviceLockTitle.isNotBlank())
        assertTrue(EnglishStrings.unlinkDeviceBtn.isNotBlank())
        assertTrue(SwahiliStrings.unlinkDeviceBtn.isNotBlank())
    }

    @Test
    fun `round 4 development fund computes expected total dynamically and enforces 50000 per active member`() {
        val members = listOf(
            Member(id = "m1", fullName = "MELIKIADI MIGIRO", role = MemberRole.MEMBER.name, status = AccountStatus.ACTIVE.name, authUid = "uid_1"),
            Member(id = "m2", fullName = "BEATUS JOHN", role = MemberRole.OWNER_ADMIN.name, status = AccountStatus.ACTIVE.name, authUid = "uid_2"),
            Member(id = "m3", fullName = "MKAMA MAGAFU", role = MemberRole.MEMBER.name, status = AccountStatus.ACTIVE.name, authUid = "uid_3"),
            Member(id = "m4", fullName = "PENDING USER", role = MemberRole.MEMBER.name, status = AccountStatus.PENDING_APPROVAL.name, authUid = "uid_4")
        )
        // Legacy un-migrated Round 4 record with 25,000 still resolves to 50,000 per member
        val legacyRound4 = Round(
            id = "round_4",
            cycleId = "cycle_1",
            roundNumber = 4L,
            roundName = "Round 4 — GROUP DEVELOPMENT FUND",
            roundType = RoundType.DEVELOPMENT_FUND.name,
            recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
            targetAmount = 75000L,
            perMemberTarget = 25000L
        )
        assertEquals(50000L, DevelopmentFundCalculator.effectivePerMemberTarget(legacyRound4))
        assertEquals(150000L, DevelopmentFundCalculator.expectedTotal(DevelopmentFundCalculator.registeredMembers(members).size))

        val r1HistoricalPayout = Contribution(
            id = "c_r1",
            cycleId = "cycle_1",
            roundId = "round_1",
            contributorMemberId = "m2",
            recipientMemberId = "m1",
            amount = 300000L,
            status = ContributionStatus.COMPLETED.name,
            historicalBaseline = true
        )
        val r4Verified = Contribution(
            id = "c_r4_m2",
            cycleId = "cycle_1",
            roundId = "round_4",
            contributorMemberId = "m2",
            contributorUid = "uid_2",
            recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
            amount = 50000L,
            status = ContributionStatus.COMPLETED.name
        )
        val r4Paid = Contribution(
            id = "c_r4_m3",
            cycleId = "cycle_1",
            roundId = "round_4",
            contributorMemberId = "m3",
            contributorUid = "uid_3",
            recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
            amount = 50000L,
            status = ContributionStatus.SIGNED_BY_CONTRIBUTOR.name
        )
        val expenses = listOf(
            DevFundExpense(id = "exp_1", amount = 10000L, status = ExpenseStatus.APPROVED.name)
        )

        val summary = DevelopmentFundCalculator.computeSummary(
            members = members,
            rounds = listOf(legacyRound4),
            contributions = listOf(r1HistoricalPayout, r4Verified, r4Paid),
            expenses = expenses,
            activeCycleId = "cycle_1"
        )

        assertFalse(r1HistoricalPayout.isDevelopmentFund())
        assertTrue(r4Verified.isDevelopmentFund())
        assertEquals(3, summary.registeredMemberCount)
        assertEquals(50000L, summary.perMemberContribution)
        assertEquals(150000L, summary.expectedTotal)
        assertEquals(50000L, summary.verifiedTotalAmount)
        assertEquals(50000L, summary.paidAwaitingAdminAmount)
        assertEquals(100000L, summary.remainingToExpected)
        assertEquals(40000L, summary.netFundBalance)

        val statusByMember = summary.memberRows.associate { it.member.id to it.status }
        assertEquals(DevFundMemberStatus.PENDING, statusByMember["m1"])
        assertEquals(DevFundMemberStatus.VERIFIED, statusByMember["m2"])
        assertEquals(DevFundMemberStatus.PAID, statusByMember["m3"])
        assertFalse(statusByMember.containsKey("m4"))

        // Adding a 4th active member increases Expected Development Fund to TSh 200,000
        val expandedMembers = members.map {
            if (it.id == "m4") it.copy(status = AccountStatus.ACTIVE.name) else it
        }
        val expandedSummary = DevelopmentFundCalculator.computeSummary(
            members = expandedMembers,
            rounds = listOf(legacyRound4),
            contributions = listOf(r1HistoricalPayout, r4Verified, r4Paid),
            expenses = expenses,
            activeCycleId = "cycle_1"
        )
        assertEquals(4, expandedSummary.registeredMemberCount)
        assertEquals(200000L, expandedSummary.expectedTotal)
    }

    @Test
    fun `resource exhausted quota error is never misclassified as permission denied`() {
        val classified = classifyFirestoreErrorDetails(
            codeName = "RESOURCE_EXHAUSTED",
            message = "Quota limit exceeded. Free daily read units per project.",
            operationType = OperationType.GET,
            path = "group_meta/circle_fund"
        )
        assertEquals(FirestoreErrorKind.QUOTA_EXHAUSTED, classified.kind)
        assertFalse(classified.userTitle.contains("Permission Denied", ignoreCase = true))
        assertTrue(classified.userTitle.contains("Quota", ignoreCase = true))
        assertTrue(classified.detailSummary().contains("group_meta/circle_fund"))
    }

    @Test
    fun `permission denied preserves exact operation and failing document path`() {
        val classified = classifyFirestoreErrorDetails(
            codeName = "PERMISSION_DENIED",
            message = "Missing or insufficient permissions.",
            operationType = OperationType.WRITE,
            path = "group_meta/circle_fund (16-doc bootstrap batch)"
        )
        assertEquals(FirestoreErrorKind.PERMISSION_DENIED, classified.kind)
        assertEquals("Access Permission Denied", classified.userTitle)
        assertTrue(classified.detailSummary().contains("WRITE"))
        assertTrue(classified.detailSummary().contains("group_meta/circle_fund (16-doc bootstrap batch)"))
    }

    @Test
    fun `all firestore and app error kinds classify distinctly without leaking stack traces`() {
        val unauth = classifyFirestoreErrorDetails("UNAUTHENTICATED", "User must be signed in.", OperationType.GET, "members")
        assertEquals(FirestoreErrorKind.UNAUTHENTICATED, unauth.kind)
        assertFalse(unauth.isTransientConnectionIssue)

        val unavail = classifyFirestoreErrorDetails("UNAVAILABLE", "The service is currently unavailable.", OperationType.LIST, "rounds")
        assertEquals(FirestoreErrorKind.UNAVAILABLE, unavail.kind)
        assertTrue(unavail.isTransientConnectionIssue)

        val timeout = classifyFirestoreErrorDetails("DEADLINE_EXCEEDED", "Request timed out\nat com.example.Repo", OperationType.WRITE, "contributions")
        assertEquals(FirestoreErrorKind.DEADLINE_EXCEEDED, timeout.kind)
        assertTrue(timeout.isTransientConnectionIssue)
        assertFalse(timeout.detailSummary().contains("\n"))

        val network = classifyFirestoreErrorDetails("NETWORK_ERROR", "Unable to resolve host firestore.googleapis.com", OperationType.GET, "group_meta/circle_fund")
        assertEquals(FirestoreErrorKind.NETWORK_ERROR, network.kind)
        assertTrue(network.isTransientConnectionIssue)

        val validation = classifyFirestoreErrorDetails("VALIDATION_ERROR", "Amount must be positive.", OperationType.CREATE, "contributions")
        assertEquals(FirestoreErrorKind.VALIDATION_ERROR, validation.kind)
        assertEquals("Amount must be positive.", validation.userMessage)

        val quota = classifyFirestoreErrorDetails("RESOURCE_EXHAUSTED", "Quota limit exceeded.", OperationType.GET, "cycles")
        assertEquals(FirestoreErrorKind.QUOTA_EXHAUSTED, quota.kind)
        assertFalse(quota.userMessage.contains("openUpgradeDialog"))
    }

    @Test
    fun `founding member ordering places MELIKIADI, BEATUS, MKAMA first then others alphabetically`() {
        val unsorted = listOf(
            Member(id = "member_zara", fullName = "ZARA ALI"),
            Member(id = "member_mkama_magafu", fullName = "MKAMA MAGAFU"),
            Member(id = "member_anna", fullName = "ANNA PETER"),
            Member(id = "member_beatus_john", fullName = "BEATUS JOHN"),
            Member(id = "member_melikiadi_migiro", fullName = "MELIKIADI MIGIRO")
        )
        val ordered = com.example.data.MemberOrder.sortedFoundingFirst(unsorted).map { it.fullName }
        assertEquals(
            listOf("MELIKIADI MIGIRO", "BEATUS JOHN", "MKAMA MAGAFU", "ANNA PETER", "ZARA ALI"),
            ordered
        )
    }

    @Test
    fun `distribution url validator allows safe http and https urls and rejects unsafe values`() {
        assertTrue(SecurityUtils.isSafeDistributionUrl("https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"))
        assertTrue(SecurityUtils.isSafeDistributionUrl("http://example.com/install"))
        assertFalse(SecurityUtils.isSafeDistributionUrl(""))
        assertFalse(SecurityUtils.isSafeDistributionUrl("javascript:alert(1)"))
        assertFalse(SecurityUtils.isSafeDistributionUrl("https://bad url with spaces.com"))
        assertFalse(SecurityUtils.isSafeDistributionUrl("https://"))
    }

    @Test
    fun `redundant memberUids sync helper skips documents already containing target uids`() {
        assertFalse(
            CircleFundRepository.needsMemberUidsSync(
                existingMemberUids = listOf("uid_admin", "uid_meli"),
                targetMemberUids = listOf("uid_admin", "uid_meli")
            )
        )
        assertTrue(
            CircleFundRepository.needsMemberUidsSync(
                existingMemberUids = listOf("uid_admin"),
                targetMemberUids = listOf("uid_admin", "uid_meli")
            )
        )
    }

    @Test
    fun `bootstrap write chunker keeps every batch strictly within 7 writes under Firestore rule batch limit`() {
        val foundingIds = (1..14).map { "doc_$it" }
        val chunks = CircleFundRepository.chunkBootstrapWrites(foundingIds)
        assertEquals(2, chunks.size)
        assertEquals(7, chunks[0].size)
        assertEquals(7, chunks[1].size)
        assertTrue(chunks.all { it.size <= CircleFundRepository.MAX_RULE_SAFE_BATCH_WRITES })
        assertTrue(CircleFundRepository.chunkBootstrapWrites(emptyList<String>()).isEmpty())
    }
}


