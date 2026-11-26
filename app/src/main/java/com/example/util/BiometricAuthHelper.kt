package com.example.util

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/**
 * Verifies device biometric credentials via the Android framework [BiometricPrompt]
 * before unlocking the Haven vault. Never unlocks without a verified OS callback.
 */
object BiometricAuthHelper {

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onAuthenticated: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onFailure("Biometric prompt requires Android 9 or higher. Enter your 4-digit PIN.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val biometricManager = context.getSystemService(BiometricManager::class.java)
            val status = biometricManager?.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            if (status != BiometricManager.BIOMETRIC_SUCCESS) {
                onFailure("Biometrics are not enrolled on this device. Enter your 4-digit PIN.")
                return
            }
        }

        try {
            val executor = context.mainExecutor
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(negativeButtonText, executor) { _, _ -> }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
            }

            val prompt = builder.build()
            val cancellationSignal = CancellationSignal()
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onAuthenticated()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onFailure(errString?.toString().orEmpty().ifBlank { "Biometric authentication unavailable." })
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onFailure("Biometric not recognized. Try again or enter your PIN.")
                    }
                }
            )
        } catch (e: Exception) {
            onFailure(e.localizedMessage ?: "Biometric authentication unavailable. Enter your PIN.")
        }
    }
}
