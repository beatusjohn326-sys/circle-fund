package com.example.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.deviceRegDataStore by preferencesDataStore(name = "circle_fund_secure_device_reg")

data class RegisteredDeviceRecord(
    val authUid: String,
    val memberId: String,
    val workspaceId: String,
    val role: String,
    val deviceBindingId: String = UUID.randomUUID().toString(),
    val registeredAtMs: Long = System.currentTimeMillis()
)

interface DeviceCryptoProvider {
    fun encrypt(plainText: ByteArray): Pair<ByteArray, ByteArray>
    fun decrypt(iv: ByteArray, cipherText: ByteArray): ByteArray
}

object AndroidKeyStoreCryptoProvider : DeviceCryptoProvider {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "circle_fund_device_reg_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plainText: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText)
        return cipher.iv to encrypted
    }

    override fun decrypt(iv: ByteArray, cipherText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return cipher.doFinal(cipherText)
    }
}

/**
 * Encrypts and stores non-secret local device-to-member workspace binding metadata using Android Keystore AES-256-GCM.
 * Never stores screen lock patterns, PINs, passwords, or backend Admin SDK credentials.
 */
class DeviceRegistrationStore(
    private val context: Context,
    private val cryptoProvider: DeviceCryptoProvider = AndroidKeyStoreCryptoProvider
) {
    private val recordKey = stringPreferencesKey("encrypted_device_registration_v1")

    suspend fun saveRegistration(record: RegisteredDeviceRecord) {
        val json = JSONObject().apply {
            put("authUid", record.authUid)
            put("memberId", record.memberId)
            put("workspaceId", record.workspaceId)
            put("role", record.role)
            put("deviceBindingId", record.deviceBindingId)
            put("registeredAtMs", record.registeredAtMs)
        }.toString()

        val (iv, cipherText) = cryptoProvider.encrypt(json.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) +
            ":" +
            Base64.encodeToString(cipherText, Base64.NO_WRAP)

        context.deviceRegDataStore.edit { prefs ->
            prefs[recordKey] = encoded
        }
    }

    suspend fun readRegistration(): RegisteredDeviceRecord? {
        val encoded = context.deviceRegDataStore.data.first()[recordKey] ?: return null
        val parts = encoded.split(":")
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val plainJson = String(cryptoProvider.decrypt(iv, cipherText), Charsets.UTF_8)
            val obj = JSONObject(plainJson)
            val authUid = obj.optString("authUid", "")
            val memberId = obj.optString("memberId", "")
            val workspaceId = obj.optString("workspaceId", "circle_fund")
            val role = obj.optString("role", "MEMBER")
            val bindingId = obj.optString("deviceBindingId", "")
            val registeredAt = obj.optLong("registeredAtMs", 0L)
            if (authUid.isBlank() || memberId.isBlank()) null
            else RegisteredDeviceRecord(
                authUid = authUid,
                memberId = memberId,
                workspaceId = workspaceId,
                role = role,
                deviceBindingId = bindingId,
                registeredAtMs = registeredAt
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clearRegistration() {
        context.deviceRegDataStore.edit { prefs ->
            prefs.remove(recordKey)
        }
    }
}
