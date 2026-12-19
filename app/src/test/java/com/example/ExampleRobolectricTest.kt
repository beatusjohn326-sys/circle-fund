package com.example

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.auth.BackgroundLockSuppressor
import com.example.auth.DeviceCryptoProvider
import com.example.auth.DeviceLockAuthManager
import com.example.auth.DeviceRegistrationStore
import com.example.auth.DeviceSecurityStatus
import com.example.auth.RegisteredDeviceRecord
import com.example.data.AccountStatus
import com.example.data.AppPreferencesStore
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.Cycle
import com.example.data.DevelopmentFundCalculator
import com.example.data.Member
import com.example.data.MemberRole
import com.example.data.PdfAndShareHelper
import com.example.data.PinVerifyResult
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.RoundType
import com.example.data.SecurityUtils
import com.example.data.WorkspaceSessionRestoreResult
import com.example.i18n.AppLanguage
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private class InMemoryAesGcmCryptoProvider : DeviceCryptoProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun encrypt(plainText: ByteArray): Pair<ByteArray, ByteArray> {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            return cipher.iv to cipher.doFinal(plainText)
        }
        override fun decrypt(iv: ByteArray, cipherText: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(cipherText)
        }
    }

    @Test
    fun `app name and firestore database id resources are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Circle Fund", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `pin rate limiting locks out after 5 failed attempts and salted hash verifies`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)
        val uid = "test_user_pin_01"
        store.setPin(uid, "2580")

        assertTrue(store.hasPin(uid))
        assertEquals(PinVerifyResult.Valid, store.verifyPinWithRateLimit(uid, "2580"))

        repeat(4) { idx ->
            val res = store.verifyPinWithRateLimit(uid, "0000")
            assertTrue(res is PinVerifyResult.Invalid)
            assertEquals(4 - idx, (res as PinVerifyResult.Invalid).remainingAttempts)
        }
        val locked = store.verifyPinWithRateLimit(uid, "0000")
        assertTrue(locked is PinVerifyResult.Locked)
        assertTrue((locked as PinVerifyResult.Locked).secondsRemaining > 0L)
    }

    @Test
    fun `language preference persists and QR code bitmap renders cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)
        store.setLanguage(AppLanguage.SW)
        assertEquals(AppLanguage.SW, store.languageFlow.first())
        store.setLanguage(AppLanguage.EN)
        assertEquals(AppLanguage.EN, store.languageFlow.first())

        val sample = Contribution(
            id = "contrib_hist_round_1",
            receiptCode = "CF-HIST-R1",
            roundName = "Round 1 — MELIKIADI MIGIRO",
            contributorName = "Group Historical Record",
            recipientName = "MELIKIADI MIGIRO",
            amount = 300000L,
            status = ContributionStatus.COMPLETED.name,
            contributorSigned = true,
            adminVerified = true,
            recipientConfirmed = true,
            contributorUid = "secret_uid_123",
            recipientUid = "secret_uid_456"
        )
        val payload = SecurityUtils.buildSanitizedQrPayload(sample)
        assertFalse(payload.contains("secret_uid_123"))
        assertFalse(payload.contains("secret_uid_456"))
        assertTrue(payload.contains("CF-HIST-R1"))

        val qrBmp = PdfAndShareHelper.generateQrBitmap(payload, 160)
        assertNotNull(qrBmp)
        assertEquals(160, qrBmp?.width)
    }

    @Test
    fun `admin pattern lock verifies, locks after 5 failures, and resets cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)
        val uid = "admin_beatus_pattern_test"
        val validPattern = listOf(0, 1, 2, 5, 8)
        val wrongPattern = listOf(0, 3, 6, 7, 8)

        assertFalse(store.hasAdminPattern(uid))
        store.setAdminPattern(uid, validPattern)
        assertTrue(store.hasAdminPattern(uid))
        assertEquals(PinVerifyResult.Valid, store.verifyAdminPatternWithRateLimit(uid, validPattern))

        repeat(4) { idx ->
            val res = store.verifyAdminPatternWithRateLimit(uid, wrongPattern)
            assertTrue(res is PinVerifyResult.Invalid)
            assertEquals(4 - idx, (res as PinVerifyResult.Invalid).remainingAttempts)
        }
        val locked = store.verifyAdminPatternWithRateLimit(uid, wrongPattern)
        assertTrue(locked is PinVerifyResult.Locked)
        assertTrue((locked as PinVerifyResult.Locked).secondsRemaining > 0L)

        store.clearAdminPatternForReset(uid)
        assertFalse(store.hasAdminPattern(uid))
        assertEquals(PinVerifyResult.NotConfigured, store.verifyAdminPatternWithRateLimit(uid, validPattern))
    }

    @Test
    fun `member salted password rate-limits after 5 invalid attempts`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)
        val uid = "member_pwd_test_01"
        val salt = SecurityUtils.generateSaltHex()
        val savedHash = SecurityUtils.hashMemberPassword("GrowTogether#1", salt)

        assertEquals(
            PinVerifyResult.Valid,
            store.verifyMemberPasswordRateLimited(uid, "GrowTogether#1", salt, savedHash)
        )

        repeat(4) { idx ->
            val res = store.verifyMemberPasswordRateLimited(uid, "WrongPass", salt, savedHash)
            assertTrue(res is PinVerifyResult.Invalid)
            assertEquals(4 - idx, (res as PinVerifyResult.Invalid).remainingAttempts)
        }
        val locked = store.verifyMemberPasswordRateLimited(uid, "WrongPass", salt, savedHash)
        assertTrue(locked is PinVerifyResult.Locked)
        assertTrue((locked as PinVerifyResult.Locked).secondsRemaining > 0L)
    }

    @Test
    fun `workspace session persists across reopen, expires after configurable timeout, and clears on lock or logout`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)
        val uid = "admin_beatus_session_test"

        // Normalize unsupported timeout values -> default 15 minutes
        store.setInactivityTimeoutMinutes(999)
        assertEquals(15, store.getInactivityTimeoutMinutes())
        store.setInactivityTimeoutMinutes(5)
        assertEquals(5, store.inactivityTimeoutMinutesFlow.first())

        val startMs = 1_700_000_000_000L
        store.markSessionUnlocked(uid, nowMs = startMs)

        // Valid reopen within 5-minute timeout -> Restored
        val restored = store.readAndValidateSession(uid, nowMs = startMs + 4 * 60_000L)
        assertTrue(restored is WorkspaceSessionRestoreResult.Restored)
        assertEquals(5, restored.timeoutMinutes)

        // Activity touch pushes forward the window
        val touchMs = startMs + 4 * 60_000L + 30_000L
        store.touchSessionActivity(uid, nowMs = touchMs)
        val stillValid = store.readAndValidateSession(uid, nowMs = touchMs + 2 * 60_000L)
        assertTrue(stillValid is WorkspaceSessionRestoreResult.Restored)

        // Beyond 5-minute timeout -> Expired and persisted session locked
        val afterTimeoutMs = touchMs + 2 * 60_000L + 5 * 60_000L
        val expired = store.readAndValidateSession(uid, nowMs = afterTimeoutMs)
        assertTrue(expired is WorkspaceSessionRestoreResult.Expired)
        val afterExpired = store.readAndValidateSession(uid, nowMs = afterTimeoutMs + 1000L)
        assertTrue(afterExpired is WorkspaceSessionRestoreResult.Locked)

        // Manual lock requires reauthentication
        store.markSessionUnlocked(uid, nowMs = afterTimeoutMs + 2000L)
        store.lockSession(uid)
        assertTrue(store.readAndValidateSession(uid, nowMs = afterTimeoutMs + 3000L) is WorkspaceSessionRestoreResult.Locked)

        // Logout clears session state
        store.markSessionUnlocked(uid, nowMs = afterTimeoutMs + 4000L)
        store.clearSessionOnLogout(uid)
        assertTrue(store.readAndValidateSession(uid, nowMs = afterTimeoutMs + 5000L) is WorkspaceSessionRestoreResult.Locked)
    }

    @Test
    fun `device registration store encrypts, decrypts, rejects tampered keys, and clears on unlink`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crypto = InMemoryAesGcmCryptoProvider()
        val store = DeviceRegistrationStore(context, crypto)

        assertNull(store.readRegistration())

        val record = RegisteredDeviceRecord(
            authUid = "uid_beatus_01",
            memberId = "member_beatus_john",
            workspaceId = "circle_fund",
            role = "OWNER_ADMIN",
            deviceBindingId = "bind_9988"
        )
        store.saveRegistration(record)

        val loaded = store.readRegistration()
        assertNotNull(loaded)
        assertEquals(record.authUid, loaded?.authUid)
        assertEquals(record.memberId, loaded?.memberId)
        assertEquals(record.workspaceId, loaded?.workspaceId)
        assertEquals(record.role, loaded?.role)
        assertEquals(record.deviceBindingId, loaded?.deviceBindingId)

        // Different AES-GCM key fails authentication tag and yields null safely
        val tamperedStore = DeviceRegistrationStore(context, InMemoryAesGcmCryptoProvider())
        assertNull(tamperedStore.readRegistration())

        store.clearRegistration()
        assertNull(store.readRegistration())
    }

    @Test
    fun `device lock security check handles Android 9 and Android 11 plus screen lock states`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val shadowKm = Shadows.shadowOf(km)

        shadowKm.setIsDeviceSecure(false)
        assertEquals(
            DeviceSecurityStatus.NoScreenLockConfigured,
            DeviceLockAuthManager.checkDeviceSecurity(context, sdkInt = Build.VERSION_CODES.P)
        )
        assertEquals(
            DeviceSecurityStatus.NoScreenLockConfigured,
            DeviceLockAuthManager.checkDeviceSecurity(context, sdkInt = Build.VERSION_CODES.R)
        )

        shadowKm.setIsDeviceSecure(true)
        assertEquals(
            DeviceSecurityStatus.Ready,
            DeviceLockAuthManager.checkDeviceSecurity(context, sdkInt = Build.VERSION_CODES.P)
        )
        assertEquals(
            DeviceSecurityStatus.Ready,
            DeviceLockAuthManager.checkDeviceSecurity(context, sdkInt = Build.VERSION_CODES.R)
        )
    }

    @Test
    fun `lock on background preference toggles and background lock suppressor consumes once`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferencesStore(context)
        assertTrue(prefs.lockOnBackgroundFlow.first())
        prefs.setLockOnBackground(false)
        assertFalse(prefs.lockOnBackgroundFlow.first())
        prefs.setLockOnBackground(true)
        assertTrue(prefs.lockOnBackgroundFlow.first())

        BackgroundLockSuppressor.clear()
        assertFalse(BackgroundLockSuppressor.consumeIfActive())
        BackgroundLockSuppressor.suppressNextStop(10_000L)
        assertTrue(BackgroundLockSuppressor.consumeIfActive())
        assertFalse(BackgroundLockSuppressor.consumeIfActive())
    }

    @Test
    fun `round 4 development fund receipt pdf, financial report pdf, and json export include 50000 formula and statuses`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val members = listOf(
            Member(id = "member_melikiadi_migiro", fullName = "MELIKIADI MIGIRO", username = "melikiadi", status = AccountStatus.ACTIVE.name, role = MemberRole.MEMBER.name),
            Member(id = "member_beatus_john", fullName = "BEATUS JOHN", username = "beatusjohn", status = AccountStatus.ACTIVE.name, role = MemberRole.OWNER_ADMIN.name),
            Member(id = "member_mkama_magafu", fullName = "MKAMA MAGAFU", username = "mkama", status = AccountStatus.ACTIVE.name, role = MemberRole.MEMBER.name)
        )
        val cycle = Cycle(id = "cycle_1", cycleNumber = 1L, title = "Cycle 1")
        val rounds = listOf(
            Round(
                id = "round_1",
                cycleId = "cycle_1",
                roundNumber = 1L,
                roundName = "Round 1 — MELIKIADI MIGIRO",
                roundType = RoundType.MEMBER_PAYOUT.name,
                recipientMemberId = "member_melikiadi_migiro",
                recipientName = "MELIKIADI MIGIRO",
                targetAmount = 300000L,
                perMemberTarget = 100000L,
                amountCollected = 300000L,
                status = RoundStatus.COMPLETED.name,
                historicalBaseline = true
            ),
            Round(
                id = "round_4",
                cycleId = "cycle_1",
                roundNumber = 4L,
                roundName = "Round 4 — GROUP DEVELOPMENT FUND",
                roundType = RoundType.DEVELOPMENT_FUND.name,
                recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
                recipientName = "GROUP DEVELOPMENT FUND",
                targetAmount = 150000L,
                perMemberTarget = 50000L,
                status = RoundStatus.UPCOMING.name
            )
        )
        val histR1 = Contribution(
            id = "contrib_hist_round_1",
            cycleId = "cycle_1",
            roundId = "round_1",
            roundName = "Round 1 — MELIKIADI MIGIRO",
            contributorMemberId = "member_beatus_john",
            contributorName = "Group Historical Record",
            recipientMemberId = "member_melikiadi_migiro",
            recipientName = "MELIKIADI MIGIRO",
            amount = 300000L,
            status = ContributionStatus.COMPLETED.name,
            historicalBaseline = true,
            contributorSigned = true,
            adminVerified = true,
            recipientConfirmed = true,
            receiptCode = "CF-HIST-R1"
        )
        val r4Beatus = Contribution(
            id = "contrib_r4_beatus",
            cycleId = "cycle_1",
            roundId = "round_4",
            roundName = "Round 4 — GROUP DEVELOPMENT FUND",
            contributorMemberId = "member_beatus_john",
            contributorName = "BEATUS JOHN",
            recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
            recipientName = "GROUP DEVELOPMENT FUND",
            amount = 50000L,
            status = ContributionStatus.COMPLETED.name,
            contributorSigned = true,
            adminVerified = true,
            adminVerifierName = "BEATUS JOHN",
            recipientConfirmed = true,
            receiptCode = "CF-R4-001"
        )
        val r4Mkama = Contribution(
            id = "contrib_r4_mkama",
            cycleId = "cycle_1",
            roundId = "round_4",
            roundName = "Round 4 — GROUP DEVELOPMENT FUND",
            contributorMemberId = "member_mkama_magafu",
            contributorName = "MKAMA MAGAFU",
            recipientMemberId = DevelopmentFundCalculator.GROUP_DEV_FUND_RECIPIENT_ID,
            recipientName = "GROUP DEVELOPMENT FUND",
            amount = 50000L,
            status = ContributionStatus.SIGNED_BY_CONTRIBUTOR.name,
            contributorSigned = true,
            receiptCode = "CF-R4-002"
        )

        val receiptLines = PdfAndShareHelper.buildReceiptLines(r4Beatus)
        assertTrue(receiptLines.any { it.first == "Fund Category:" && it.second.contains("50,000") })
        assertTrue(receiptLines.any { it.first == "Amount:" && it.second == "TSh 50,000" })

        val sections = PdfAndShareHelper.buildFinancialReportSections(
            members = members,
            rounds = rounds,
            contributions = listOf(histR1, r4Beatus, r4Mkama),
            expenses = emptyList()
        )
        assertTrue(sections.statusLines.any { it.contains("Member Payouts Completed") && it.contains("TSh 300,000") })
        assertTrue(sections.statusLines.any { it.contains("Group Development Fund Verified Inflow") && it.contains("TSh 50,000") })
        assertTrue(sections.memberPayoutLines.any { it.contains("MELIKIADI MIGIRO") && it.contains("Received TSh 300,000") })
        assertTrue(sections.roundLines.any { it.contains("R4: Round 4 — GROUP DEVELOPMENT FUND") && it.contains("TSh 150,000") })
        assertTrue(sections.devFundLines.any { it.contains("3 registered members × TSh 50,000 = TSh 150,000") })
        assertTrue(sections.devFundLines.any { it.contains("MELIKIADI MIGIRO: TSh 50,000 — PENDING") })
        assertTrue(sections.devFundLines.any { it.contains("BEATUS JOHN: TSh 50,000 — VERIFIED") })
        assertTrue(sections.devFundLines.any { it.contains("MKAMA MAGAFU: TSh 50,000 — PAID") })

        val backupFile = PdfAndShareHelper.exportBackupJsonFile(
            context = context,
            members = members,
            cycles = listOf(cycle),
            rounds = rounds,
            contributions = listOf(histR1, r4Beatus, r4Mkama),
            expenses = emptyList(),
            auditLogs = emptyList()
        )
        val json = JSONObject(backupFile.readText())
        val devObj = json.getJSONObject("round4DevelopmentFund")
        assertEquals(3, devObj.getInt("registeredMembers"))
        assertEquals(50000L, devObj.getLong("perMemberTsh"))
        assertEquals(150000L, devObj.getLong("expectedTotal"))
        assertEquals(50000L, devObj.getLong("verifiedTotal"))
        assertEquals(50000L, devObj.getLong("paidAwaitingAdmin"))
        val statuses = devObj.getJSONArray("memberStatuses")
        assertEquals(3, statuses.length())
        assertEquals("PENDING", statuses.getJSONObject(0).getString("status"))
        assertEquals("VERIFIED", statuses.getJSONObject(1).getString("status"))
        assertEquals("PAID", statuses.getJSONObject(2).getString("status"))
    }
}

