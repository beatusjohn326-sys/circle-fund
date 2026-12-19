package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.UnknownHostException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

enum class FirestoreErrorKind {
    QUOTA_EXHAUSTED,
    PERMISSION_DENIED,
    UNAUTHENTICATED,
    UNAVAILABLE,
    DEADLINE_EXCEEDED,
    NETWORK_ERROR,
    VALIDATION_ERROR,
    OTHER
}

data class ClassifiedFirestoreError(
    val kind: FirestoreErrorKind,
    val codeName: String,
    val path: String?,
    val operationType: OperationType?,
    val rawMessage: String,
    val userTitle: String,
    val userMessage: String
) {
    val isTransientConnectionIssue: Boolean
        get() = kind == FirestoreErrorKind.UNAVAILABLE ||
            kind == FirestoreErrorKind.DEADLINE_EXCEEDED ||
            kind == FirestoreErrorKind.NETWORK_ERROR

    fun detailSummary(): String {
        val opPart = listOfNotNull(operationType?.value?.uppercase(), path).joinToString(" ")
        val prefix = if (opPart.isNotBlank()) "$codeName ($opPart)" else codeName
        // Keep summaries concise and free of stack traces
        val cleanRaw = rawMessage.lineSequence().firstOrNull().orEmpty().take(220)
        return "$prefix: $cleanRaw"
    }
}

class CircleFundFirestoreException(
    val classified: ClassifiedFirestoreError,
    cause: Throwable? = null
) : Exception(classified.detailSummary(), cause)

fun classifyFirestoreErrorDetails(
    codeName: String?,
    message: String?,
    operationType: OperationType? = null,
    path: String? = null
): ClassifiedFirestoreError {
    val cleanCode = codeName?.trim()?.uppercase().orEmpty()
    val raw = message?.trim().orEmpty().lineSequence().firstOrNull().orEmpty().take(240)
        .ifBlank { cleanCode.ifBlank { "Unknown error" } }
    val opLabel = operationType?.value ?: "operation"
    val pathSuffix = if (!path.isNullOrBlank()) " on '$path'" else ""

    val isQuota = cleanCode == "RESOURCE_EXHAUSTED" ||
        raw.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
        raw.contains("Quota limit exceeded", ignoreCase = true) ||
        raw.contains("Free daily read units", ignoreCase = true) ||
        raw.contains("quota exceeded", ignoreCase = true)

    if (isQuota) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.QUOTA_EXHAUSTED,
            codeName = cleanCode.ifBlank { "RESOURCE_EXHAUSTED" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Daily Quota Reached",
            userMessage = "CIRCLE FUND has reached today's free-tier Firestore usage limit during $opLabel$pathSuffix. Your account permissions and saved records are safe. Cached data remains viewable, and daily limits reset automatically tomorrow."
        )
    }

    val isPermissionDenied = cleanCode == "PERMISSION_DENIED" ||
        raw.contains("PERMISSION_DENIED", ignoreCase = true) ||
        raw.contains("Missing or insufficient permissions", ignoreCase = true)

    if (isPermissionDenied) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.PERMISSION_DENIED,
            codeName = cleanCode.ifBlank { "PERMISSION_DENIED" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Access Permission Denied",
            userMessage = "Security rules blocked $opLabel$pathSuffix. Make sure you are signed in with the authorized Google account and that your member account is active for this action."
        )
    }

    val isUnauthenticated = cleanCode == "UNAUTHENTICATED" ||
        raw.contains("UNAUTHENTICATED", ignoreCase = true) ||
        raw.contains("must be signed in", ignoreCase = true)

    if (isUnauthenticated) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.UNAUTHENTICATED,
            codeName = cleanCode.ifBlank { "UNAUTHENTICATED" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Sign-In Session Expired",
            userMessage = "Your sign-in session could not be verified for $opLabel$pathSuffix. Tap Retry Sync, or unlink this device and sign in again with Google."
        )
    }

    val isTimeout = cleanCode == "DEADLINE_EXCEEDED" ||
        raw.contains("DEADLINE_EXCEEDED", ignoreCase = true) ||
        raw.contains("timed out", ignoreCase = true) ||
        raw.contains("timeout", ignoreCase = true)

    if (isTimeout) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.DEADLINE_EXCEEDED,
            codeName = cleanCode.ifBlank { "DEADLINE_EXCEEDED" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Request Timed Out",
            userMessage = "The server took too long to respond for $opLabel$pathSuffix. Your workspace stays unlocked — wait a moment and tap Retry Sync."
        )
    }

    val isNetwork = cleanCode == "NETWORK_ERROR" ||
        raw.contains("Unable to resolve host", ignoreCase = true) ||
        raw.contains("No address associated", ignoreCase = true) ||
        raw.contains("Failed to connect", ignoreCase = true) ||
        raw.contains("network error", ignoreCase = true) ||
        raw.contains("client is offline", ignoreCase = true) ||
        raw.contains("offline", ignoreCase = true)

    if (isNetwork) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.NETWORK_ERROR,
            codeName = cleanCode.ifBlank { "NETWORK_ERROR" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "No Internet Connection",
            userMessage = "Unable to connect for $opLabel$pathSuffix. Check Wi-Fi or mobile data and tap Retry Sync. Saved records remain available offline where cached."
        )
    }

    val isUnavailable = cleanCode == "UNAVAILABLE" ||
        raw.contains("UNAVAILABLE", ignoreCase = true) ||
        raw.contains("service is currently unavailable", ignoreCase = true)

    if (isUnavailable) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.UNAVAILABLE,
            codeName = cleanCode.ifBlank { "UNAVAILABLE" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Service Temporarily Unavailable",
            userMessage = "Firestore is temporarily unavailable for $opLabel$pathSuffix. Your data and workspace access are unchanged — please try again shortly."
        )
    }

    val isValidation = cleanCode == "VALIDATION_ERROR" ||
        cleanCode == "INVALID_ARGUMENT"

    if (isValidation) {
        return ClassifiedFirestoreError(
            kind = FirestoreErrorKind.VALIDATION_ERROR,
            codeName = cleanCode.ifBlank { "VALIDATION_ERROR" },
            path = path,
            operationType = operationType,
            rawMessage = raw,
            userTitle = "Check Entered Details",
            userMessage = raw
        )
    }

    return ClassifiedFirestoreError(
        kind = FirestoreErrorKind.OTHER,
        codeName = cleanCode.ifBlank { "SYNC_ERROR" },
        path = path,
        operationType = operationType,
        rawMessage = raw,
        userTitle = "Unable to Complete Action",
        userMessage = "An unexpected issue occurred during $opLabel$pathSuffix. Please review your connection and tap Retry Sync."
    )
}

fun classifyFirestoreError(
    exception: Throwable,
    operationType: OperationType? = null,
    path: String? = null
): ClassifiedFirestoreError {
    val causes = generateSequence(exception) { it.cause }.toList()
    val alreadyClassified = causes.filterIsInstance<CircleFundFirestoreException>().firstOrNull()
    if (alreadyClassified != null) {
        return alreadyClassified.classified
    }
    val validationError = causes.firstOrNull {
        it is IllegalArgumentException || it is IllegalStateException
    }
    val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreError == null && validationError != null) {
        val msg = validationError.message.orEmpty()
        val isAuthMsg = msg.contains("must be signed in", ignoreCase = true)
        return classifyFirestoreErrorDetails(
            codeName = if (isAuthMsg) "UNAUTHENTICATED" else "VALIDATION_ERROR",
            message = msg,
            operationType = operationType,
            path = path
        )
    }
    val hasNetworkCause = causes.any { it is UnknownHostException || it is IOException }
    val codeName = when {
        firestoreError != null -> firestoreError.code.name
        hasNetworkCause -> "NETWORK_ERROR"
        else -> null
    }
    val rawMessage = firestoreError?.message ?: exception.message ?: exception.javaClass.simpleName
    return classifyFirestoreErrorDetails(
        codeName = codeName,
        message = rawMessage,
        operationType = operationType,
        path = path
    )
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val firestoreCode = (rootError as? FirebaseFirestoreException)?.code?.name
    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("code", firestoreCode ?: rootError.javaClass.simpleName)
        put("error", rootError.message ?: rootError.javaClass.simpleName)
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    try {
        Log.e("FirestoreError", "Firestore Error: $jsonString")
    } catch (_: Throwable) {
        // Safe in pure JVM unit tests where android.util.Log is stubbed
    }
    return jsonString
}
