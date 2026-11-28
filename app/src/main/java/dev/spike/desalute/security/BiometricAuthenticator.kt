package dev.spike.desalute.security

import android.app.Activity
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

sealed interface AuthResult {
    data class Success(val cipher: Cipher) : AuthResult

    data object Cancelled : AuthResult

    data class Error(val message: String) : AuthResult
}

/** Fingerprint (or other strong biometric) with the device PIN/pattern/password as fallback. */
class BiometricAuthenticator {
    suspend fun authenticate(
        activity: Activity,
        cipher: Cipher,
        title: String,
        subtitle: String,
    ): AuthResult = try {
        prompt(activity, cipher, title, subtitle)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Some devices reject the prompt itself (e.g. an unsupported authenticator combination).
        AuthResult.Error(e.technicalDetail())
    }

    private suspend fun prompt(
        activity: Activity,
        cipher: Cipher,
        title: String,
        subtitle: String,
    ): AuthResult = suspendCancellableCoroutine { cont ->
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .setConfirmationRequired(false)
            .build()
        val cancel = CancellationSignal()
        cont.invokeOnCancellation { cancel.cancel() }
        prompt.authenticate(
            BiometricPrompt.CryptoObject(cipher),
            cancel,
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authorised = result.cryptoObject?.cipher
                    if (cont.isActive) {
                        cont.resume(if (authorised != null) AuthResult.Success(authorised) else AuthResult.Cancelled)
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (!cont.isActive) return
                    val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    cont.resume(if (cancelled) AuthResult.Cancelled else AuthResult.Error(errString.toString()))
                }
            },
        )
    }
}
