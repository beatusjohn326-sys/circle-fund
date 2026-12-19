package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "circle_fund_prefs")

object SecurityUtils {
    private val tshFormat = NumberFormat.getNumberInstance(Locale.US)

    fun formatTsh(amount: Long): String = "TSh ${tshFormat.format(amount)}"

    fun nowLabel(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    fun todayLabel(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String = sha256Hex("$salt:$pin")

    fun normalizePhoneDigits(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        return when {
            digits.length == 10 && digits.startsWith("0") -> "255${digits.drop(1)}"
            else -> digits
        }
    }

    fun isValidPhoneDigits(raw: String): Boolean {
        val norm = normalizePhoneDigits(raw)
        return norm.length in 9..15
    }

    fun normalizePattern(nodes: List<Int>): String =
        nodes.distinct().filter { it in 0..8 }.joinToString("-")

    fun hashPattern(nodes: List<Int>, salt: String): String =
        sha256Hex("PATTERN:$salt:${normalizePattern(nodes)}")

    fun hashMemberPassword(password: String, salt: String): String =
        sha256Hex("PWD:$salt:$password")

    fun buildSanitizedQrPayload(contribution: Contribution): String {
        // Strictly sanitized: NO phone numbers, emails, UIDs, or credentials
        return JSONObject().apply {
            put("app", "CIRCLE_FUND")
            put("receiptCode", contribution.receiptCode)
            put("txId", contribution.id)
            put("round", contribution.roundName)
            put("contributor", contribution.contributorName)
            put("recipient", contribution.recipientName)
            put("amountTsh", contribution.amount)
            put("status", contribution.status)
            put("contributorSigned", contribution.contributorSigned)
            put("adminVerified", contribution.adminVerified)
            put("recipientConfirmed", contribution.recipientConfirmed)
            put("date", contribution.recipientConfirmedAtLabel.ifBlank { contribution.adminVerifiedAtLabel.ifBlank { contribution.contributorSignedAtLabel } })
        }.toString()
    }

    fun compressImageToBase64(context: Context, uri: Uri, maxDim: Int = 640, maxChars: Int = 140000): String? {
        return try {
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            val original = stream.use { BitmapFactory.decodeStream(it) } ?: return null
            val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
            val w = (original.width * ratio).toInt().coerceAtLeast(1)
            val h = (original.height * ratio).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(original, w, h, true)
            var quality = 75
            var encoded = ""
            while (quality >= 25) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= maxChars) break
                quality -= 15
            }
            if (encoded.length <= maxChars) encoded else null
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
            parts.size == 1 -> parts.first().take(2).uppercase()
            else -> "CF"
        }
    }

    fun isSafeDistributionUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.length > 400) return false
        val lower = trimmed.lowercase(Locale.US)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val hostPart = trimmed.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        return hostPart.isNotBlank() && !hostPart.contains(' ')
    }
}

class AppPreferencesStore(private val context: Context) {
    private val langKey = stringPreferencesKey("app_language")
    private val deviceAlertsKey = booleanPreferencesKey("device_alerts_enabled")

    val languageFlow: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        val raw = prefs[langKey] ?: AppLanguage.EN.code
        AppLanguage.entries.firstOrNull { it.code == raw } ?: AppLanguage.EN
    }

    val deviceAlertsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[deviceAlertsKey] ?: false
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[langKey] = language.code }
    }

    suspend fun setDeviceAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[deviceAlertsKey] = enabled }
    }

    suspend fun hasPin(uid: String): Boolean {
        val hashKey = stringPreferencesKey("pin_hash_$uid")
        return !context.dataStore.data.first()[hashKey].isNullOrBlank()
    }

    suspend fun setPin(uid: String, pin: String) {
        val salt = SecurityUtils.generateSaltHex()
        val hash = SecurityUtils.hashPin(pin, salt)
        context.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("pin_salt_$uid")] = salt
            prefs[stringPreferencesKey("pin_hash_$uid")] = hash
            prefs[intPreferencesKey("pin_fail_$uid")] = 0
            prefs[longPreferencesKey("pin_lock_until_$uid")] = 0L
        }
    }

    suspend fun verifyPinWithRateLimit(uid: String, pin: String): PinVerifyResult {
        val now = System.currentTimeMillis()
        val prefs = context.dataStore.data.first()
        val lockUntil = prefs[longPreferencesKey("pin_lock_until_$uid")] ?: 0L
        if (now < lockUntil) {
            val secLeft = ((lockUntil - now) / 1000L).coerceAtLeast(1L)
            return PinVerifyResult.Locked(secLeft)
        }
        val salt = prefs[stringPreferencesKey("pin_salt_$uid")] ?: return PinVerifyResult.NotConfigured
        val savedHash = prefs[stringPreferencesKey("pin_hash_$uid")] ?: return PinVerifyResult.NotConfigured
        val matches = SecurityUtils.hashPin(pin, salt) == savedHash
        return if (matches) {
            context.dataStore.edit {
                it[intPreferencesKey("pin_fail_$uid")] = 0
                it[longPreferencesKey("pin_lock_until_$uid")] = 0L
            }
            PinVerifyResult.Valid
        } else {
            val fails = (prefs[intPreferencesKey("pin_fail_$uid")] ?: 0) + 1
            val lockDurationMs = if (fails >= 5) 30_000L * (1 shl (fails - 5).coerceAtMost(3)) else 0L
            context.dataStore.edit {
                it[intPreferencesKey("pin_fail_$uid")] = fails
                if (lockDurationMs > 0L) {
                    it[longPreferencesKey("pin_lock_until_$uid")] = now + lockDurationMs
                }
            }
            if (lockDurationMs > 0L) {
                PinVerifyResult.Locked(lockDurationMs / 1000L)
            } else {
                PinVerifyResult.Invalid(5 - fails)
            }
        }
    }

    suspend fun hasAdminPattern(uid: String): Boolean {
        return !context.dataStore.data.first()[stringPreferencesKey("admin_pattern_hash_$uid")].isNullOrBlank()
    }

    suspend fun setAdminPattern(uid: String, nodes: List<Int>) {
        require(nodes.distinct().size >= 4) { "Pattern must connect at least 4 dots." }
        val salt = SecurityUtils.generateSaltHex()
        val hash = SecurityUtils.hashPattern(nodes, salt)
        context.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("admin_pattern_salt_$uid")] = salt
            prefs[stringPreferencesKey("admin_pattern_hash_$uid")] = hash
            prefs[intPreferencesKey("admin_pattern_fail_$uid")] = 0
            prefs[longPreferencesKey("admin_pattern_lock_until_$uid")] = 0L
        }
    }

    suspend fun clearAdminPatternForReset(uid: String) {
        context.dataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("admin_pattern_salt_$uid"))
            prefs.remove(stringPreferencesKey("admin_pattern_hash_$uid"))
            prefs[intPreferencesKey("admin_pattern_fail_$uid")] = 0
            prefs[longPreferencesKey("admin_pattern_lock_until_$uid")] = 0L
        }
    }

    suspend fun verifyAdminPatternWithRateLimit(uid: String, nodes: List<Int>): PinVerifyResult {
        val now = System.currentTimeMillis()
        val prefs = context.dataStore.data.first()
        val lockUntil = prefs[longPreferencesKey("admin_pattern_lock_until_$uid")] ?: 0L
        if (now < lockUntil) {
            val secLeft = ((lockUntil - now) / 1000L).coerceAtLeast(1L)
            return PinVerifyResult.Locked(secLeft)
        }
        val salt = prefs[stringPreferencesKey("admin_pattern_salt_$uid")] ?: return PinVerifyResult.NotConfigured
        val savedHash = prefs[stringPreferencesKey("admin_pattern_hash_$uid")] ?: return PinVerifyResult.NotConfigured
        val matches = SecurityUtils.hashPattern(nodes, salt) == savedHash
        return if (matches) {
            context.dataStore.edit {
                it[intPreferencesKey("admin_pattern_fail_$uid")] = 0
                it[longPreferencesKey("admin_pattern_lock_until_$uid")] = 0L
            }
            PinVerifyResult.Valid
        } else {
            val fails = (prefs[intPreferencesKey("admin_pattern_fail_$uid")] ?: 0) + 1
            val lockDurationMs = if (fails >= 5) 30_000L * (1 shl (fails - 5).coerceAtMost(3)) else 0L
            context.dataStore.edit {
                it[intPreferencesKey("admin_pattern_fail_$uid")] = fails
                if (lockDurationMs > 0L) {
                    it[longPreferencesKey("admin_pattern_lock_until_$uid")] = now + lockDurationMs
                }
            }
            if (lockDurationMs > 0L) {
                PinVerifyResult.Locked(lockDurationMs / 1000L)
            } else {
                PinVerifyResult.Invalid(5 - fails)
            }
        }
    }

    suspend fun verifyMemberPasswordRateLimited(
        uid: String,
        password: String,
        salt: String,
        savedHash: String
    ): PinVerifyResult {
        val now = System.currentTimeMillis()
        val prefs = context.dataStore.data.first()
        val lockUntil = prefs[longPreferencesKey("member_pwd_lock_until_$uid")] ?: 0L
        if (now < lockUntil) {
            val secLeft = ((lockUntil - now) / 1000L).coerceAtLeast(1L)
            return PinVerifyResult.Locked(secLeft)
        }
        if (salt.isBlank() || savedHash.isBlank()) return PinVerifyResult.NotConfigured
        val matches = SecurityUtils.hashMemberPassword(password, salt) == savedHash
        return if (matches) {
            context.dataStore.edit {
                it[intPreferencesKey("member_pwd_fail_$uid")] = 0
                it[longPreferencesKey("member_pwd_lock_until_$uid")] = 0L
            }
            PinVerifyResult.Valid
        } else {
            val fails = (prefs[intPreferencesKey("member_pwd_fail_$uid")] ?: 0) + 1
            val lockDurationMs = if (fails >= 5) 30_000L * (1 shl (fails - 5).coerceAtMost(3)) else 0L
            context.dataStore.edit {
                it[intPreferencesKey("member_pwd_fail_$uid")] = fails
                if (lockDurationMs > 0L) {
                    it[longPreferencesKey("member_pwd_lock_until_$uid")] = now + lockDurationMs
                }
            }
            if (lockDurationMs > 0L) {
                PinVerifyResult.Locked(lockDurationMs / 1000L)
            } else {
                PinVerifyResult.Invalid(5 - fails)
            }
        }
    }

    private val timeoutMinutesKey = intPreferencesKey("workspace_inactivity_timeout_minutes")
    private val lockOnBackgroundKey = booleanPreferencesKey("workspace_lock_on_background")

    val inactivityTimeoutMinutesFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        normalizeTimeoutMinutes(prefs[timeoutMinutesKey] ?: DEFAULT_INACTIVITY_TIMEOUT_MINUTES)
    }

    val lockOnBackgroundFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lockOnBackgroundKey] ?: true
    }

    suspend fun getInactivityTimeoutMinutes(): Int =
        normalizeTimeoutMinutes(context.dataStore.data.first()[timeoutMinutesKey] ?: DEFAULT_INACTIVITY_TIMEOUT_MINUTES)

    suspend fun setInactivityTimeoutMinutes(minutes: Int) {
        val safe = normalizeTimeoutMinutes(minutes)
        context.dataStore.edit { it[timeoutMinutesKey] = safe }
    }

    suspend fun setLockOnBackground(enabled: Boolean) {
        context.dataStore.edit { it[lockOnBackgroundKey] = enabled }
    }

    suspend fun markSessionUnlocked(uid: String, nowMs: Long = System.currentTimeMillis()) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[booleanPreferencesKey("ws_session_unlocked_$uid")] = true
            prefs[longPreferencesKey("ws_last_activity_$uid")] = nowMs
        }
    }

    suspend fun touchSessionActivity(uid: String, nowMs: Long = System.currentTimeMillis()) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            if (prefs[booleanPreferencesKey("ws_session_unlocked_$uid")] == true) {
                prefs[longPreferencesKey("ws_last_activity_$uid")] = nowMs
            }
        }
    }

    suspend fun lockSession(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[booleanPreferencesKey("ws_session_unlocked_$uid")] = false
        }
    }

    suspend fun clearSessionOnLogout(uid: String) {
        if (uid.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[booleanPreferencesKey("ws_session_unlocked_$uid")] = false
            prefs.remove(longPreferencesKey("ws_last_activity_$uid"))
        }
    }

    suspend fun readAndValidateSession(
        uid: String,
        nowMs: Long = System.currentTimeMillis()
    ): WorkspaceSessionRestoreResult {
        if (uid.isBlank()) return WorkspaceSessionRestoreResult.Locked(DEFAULT_INACTIVITY_TIMEOUT_MINUTES)
        val prefs = context.dataStore.data.first()
        val timeoutMinutes = normalizeTimeoutMinutes(prefs[timeoutMinutesKey] ?: DEFAULT_INACTIVITY_TIMEOUT_MINUTES)
        val unlocked = prefs[booleanPreferencesKey("ws_session_unlocked_$uid")] ?: false
        if (!unlocked) {
            return WorkspaceSessionRestoreResult.Locked(timeoutMinutes)
        }
        val lastActivity = prefs[longPreferencesKey("ws_last_activity_$uid")] ?: 0L
        val timeoutMs = timeoutMinutes * 60_000L
        if (lastActivity <= 0L || (nowMs - lastActivity) >= timeoutMs) {
            context.dataStore.edit {
                it[booleanPreferencesKey("ws_session_unlocked_$uid")] = false
            }
            return WorkspaceSessionRestoreResult.Expired(timeoutMinutes)
        }
        context.dataStore.edit {
            it[longPreferencesKey("ws_last_activity_$uid")] = nowMs
        }
        return WorkspaceSessionRestoreResult.Restored(timeoutMinutes)
    }

    companion object {
        const val DEFAULT_INACTIVITY_TIMEOUT_MINUTES = 15
        val SUPPORTED_TIMEOUT_MINUTES = listOf(1, 5, 15, 30, 60)

        fun normalizeTimeoutMinutes(minutes: Int): Int =
            if (minutes in SUPPORTED_TIMEOUT_MINUTES) minutes else DEFAULT_INACTIVITY_TIMEOUT_MINUTES
    }
}

sealed interface WorkspaceSessionRestoreResult {
    val timeoutMinutes: Int
    data class Restored(override val timeoutMinutes: Int) : WorkspaceSessionRestoreResult
    data class Expired(override val timeoutMinutes: Int) : WorkspaceSessionRestoreResult
    data class Locked(override val timeoutMinutes: Int) : WorkspaceSessionRestoreResult
}

sealed interface PinVerifyResult {
    data object Valid : PinVerifyResult
    data object NotConfigured : PinVerifyResult
    data class Invalid(val remainingAttempts: Int) : PinVerifyResult
    data class Locked(val secondsRemaining: Long) : PinVerifyResult
}
