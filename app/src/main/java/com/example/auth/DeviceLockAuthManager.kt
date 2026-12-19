package com.example.auth

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

tailrec fun Context?.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

sealed interface DeviceSecurityStatus {
    data object Ready : DeviceSecurityStatus
    data object NoScreenLockConfigured : DeviceSecurityStatus
}

sealed interface DeviceAuthResult {
    data object Authenticated : DeviceAuthResult
    data object NoScreenLock : DeviceAuthResult
    data class CancelledOrFailed(val message: String) : DeviceAuthResult
}

object BackgroundLockSuppressor {
    @Volatile
    private var suppressUntilMs: Long = 0L

    fun suppressNextStop(windowMs: Long = 15_000L) {
        suppressUntilMs = System.currentTimeMillis() + windowMs
    }

    fun consumeIfActive(): Boolean {
        val until = suppressUntilMs
        suppressUntilMs = 0L
        return until > 0L && System.currentTimeMillis() <= until
    }

    fun clear() {
        suppressUntilMs = 0L
    }
}

object DeviceLockAuthManager {

    fun checkDeviceSecurity(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): DeviceSecurityStatus {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = km?.isDeviceSecure == true
        if (!isDeviceSecure) {
            return DeviceSecurityStatus.NoScreenLockConfigured
        }
        if (sdkInt >= Build.VERSION_CODES.R) {
            val bm = BiometricManager.from(context)
            val status = bm.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            if (status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                return DeviceSecurityStatus.NoScreenLockConfigured
            }
        }
        return DeviceSecurityStatus.Ready
    }

    fun authenticateWithDeviceLock(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        description: String,
        keyguardLauncher: ActivityResultLauncher<Intent>,
        onResult: (DeviceAuthResult) -> Unit
    ) {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure != true) {
            onResult(DeviceAuthResult.NoScreenLock)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = BiometricManager.from(activity)
            val canAuth = bm.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            if (canAuth == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
                onResult(DeviceAuthResult.NoScreenLock)
                return
            }
            if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setDescription(description)
                    .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build()

                val executor = ContextCompat.getMainExecutor(activity)
                val prompt = BiometricPrompt(
                    activity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            super.onAuthenticationSucceeded(result)
                            onResult(DeviceAuthResult.Authenticated)
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            super.onAuthenticationError(errorCode, errString)
                            if (errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL) {
                                onResult(DeviceAuthResult.NoScreenLock)
                            } else {
                                onResult(
                                    DeviceAuthResult.CancelledOrFailed(
                                        errString.toString().ifBlank { "Device authentication was cancelled." }
                                    )
                                )
                            }
                        }

                        override fun onAuthenticationFailed() {
                            super.onAuthenticationFailed()
                            // System dialog handles retry feedback inline until success or error/cancel.
                        }
                    }
                )
                prompt.authenticate(promptInfo)
                return
            }
        }

        // Android 10 and older (including Android 9 / API 28-29) or OEM Keyguard fallback
        @Suppress("DEPRECATION")
        val confirmIntent = km.createConfirmDeviceCredentialIntent(title, description)
        if (confirmIntent != null) {
            keyguardLauncher.launch(confirmIntent)
        } else {
            onResult(DeviceAuthResult.NoScreenLock)
        }
    }

    fun openDeviceLockSettings(context: Context) {
        BackgroundLockSuppressor.suppressNextStop(60_000L)
        val setLockIntent = Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val securityIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(setLockIntent)
        } catch (_: Exception) {
            runCatching { context.startActivity(securityIntent) }
        }
    }
}
