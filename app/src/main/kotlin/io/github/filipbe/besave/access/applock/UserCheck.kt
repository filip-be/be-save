package io.github.filipbe.besave.access.applock

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import io.github.filipbe.besave.R
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Asks for the fingerprint, face or PIN that the phone already knows. */
interface UserCheck {
    fun hasScreenLock(): Boolean

    /** Returns false if the User cancels or fails. */
    suspend fun passes(): Boolean
}

/** Needs an activity as its [context], because Android shows the check on top of it. */
class PhoneUserCheck(private val context: Context) : UserCheck {

    override fun hasScreenLock() = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    override suspend fun passes() = suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = finish(true)

            /** Also covers cancelling. A finger that is not recognised can try again and does not end up here. */
            override fun onAuthenticationError(code: Int, message: CharSequence) = finish(false)

            private fun finish(passed: Boolean) {
                if (continuation.isActive) continuation.resume(passed)
            }
        }
        BiometricPrompt.Builder(context)
            .setTitle(context.getString(R.string.unlock_title))
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
            .authenticate(cancellation, context.mainExecutor, callback)
    }
}
