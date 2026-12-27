package io.github.gvrgowtham.securopass.security

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.gvrgowtham.securopass.data.local.AppPreferences
import io.github.gvrgowtham.securopass.data.sync.BlockStoreKeyBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates the 3-layer key architecture:
 *  1. In-memory [UnlockSessionManager] (default 5-minute window after first biometric unlock)
 *  2. Hardware-backed [KeystoreBiometricKeyManager] (0s validity CryptoObject biometric gate)
 *  3. [BlockStoreKeyBackup] (end-to-end encrypted cloud backup of the 256-bit DEK)
 */
class VaultKeyCoordinator(
    private val appContext: Context,
    private val preferences: AppPreferences,
    private val keystoreManager: KeystoreBiometricKeyManager,
    private val blockStoreKeyBackup: BlockStoreKeyBackup,
    private val sessionManager: UnlockSessionManager
) {
    fun canUseStrongBiometrics(): Boolean {
        val manager = BiometricManager.from(appContext)
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun canUseDeviceCredential(): Boolean {
        val manager = BiometricManager.from(appContext)
        return manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Ensures an unlocked DEK is available for an operation.
     * - If the 5-minute session is already active, invokes [onUnlocked] immediately with NO prompt.
     * - Otherwise prompts biometric authentication (or initializes/restores DEK on first use).
     * - When [startSession] is false (one-off Settings tasks like Drive backup or Transfer Key QR),
     *   the DEK is used for this single operation and wiped immediately without starting a timed
     *   unlock session.
     *
     * Note: [onUnlocked] receives a defensive copy of the DEK which is wiped once it returns.
     */
    fun requireUnlockedDek(
        activity: FragmentActivity,
        scope: CoroutineScope,
        title: String = "Unlock password",
        subtitle: String = "Verify your fingerprint to access credentials",
        startSession: Boolean = true,
        onUnlocked: suspend (ByteArray) -> Unit,
        onError: (String) -> Unit
    ) {
        val cached = sessionManager.getActiveDekCopy()
        if (cached != null) {
            scope.launch {
                try {
                    onUnlocked(cached)
                } finally {
                    VaultCrypto.wipe(cached)
                }
            }
            return
        }

        scope.launch {
            val settings = preferences.getSettings()
            val stored = preferences.getWrappedDek()

            if (stored == null) {
                // First run on this device: try restoring DEK from Block Store E2EE before creating a new one
                val restoredDek = blockStoreKeyBackup.retrieveDek().getOrNull()
                val dekToSeal = restoredDek ?: VaultCrypto.generateDek()
                sealAndUnlockDek(
                    activity = activity,
                    scope = scope,
                    dek = dekToSeal,
                    timeoutMs = settings.unlockTimeoutMs,
                    startSession = startSession,
                    title = if (restoredDek != null) "Restore vault key" else "Protect your vault",
                    subtitle = if (restoredDek != null) {
                        "Your encryption key was recovered. Confirm fingerprint to finish setup."
                    } else {
                        "Confirm fingerprint to seal your encryption key on this device."
                    },
                    onUnlocked = onUnlocked,
                    onError = onError
                )
            } else {
                val (wrappedBytes, usesDeviceFallback) = stored
                unwrapExistingDek(
                    activity = activity,
                    scope = scope,
                    wrappedBytes = wrappedBytes,
                    usesDeviceFallback = usesDeviceFallback,
                    timeoutMs = settings.unlockTimeoutMs,
                    startSession = startSession,
                    title = title,
                    subtitle = subtitle,
                    onUnlocked = onUnlocked,
                    onError = onError
                )
            }
        }
    }

    /**
     * Guardrail #2: Imports a 256-bit DEK scanned from a Transfer Key QR code and seals it into
     * this device's Keystore + Block Store without starting a timed unlock session.
     */
    fun importTransferKeyDek(
        activity: FragmentActivity,
        scope: CoroutineScope,
        importedDek: ByteArray,
        startSession: Boolean = false,
        onImported: suspend (ByteArray) -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            val timeoutMs = preferences.getSettings().unlockTimeoutMs
            sealAndUnlockDek(
                activity = activity,
                scope = scope,
                dek = importedDek.copyOf(),
                timeoutMs = timeoutMs,
                startSession = startSession,
                title = "Import transfer key",
                subtitle = "Verify fingerprint to seal the imported vault key on this device",
                onUnlocked = onImported,
                onError = onError
            )
        }
    }

    private fun sealAndUnlockDek(
        activity: FragmentActivity,
        scope: CoroutineScope,
        dek: ByteArray,
        timeoutMs: Long,
        startSession: Boolean,
        title: String,
        subtitle: String,
        onUnlocked: suspend (ByteArray) -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        if (canUseStrongBiometrics()) {
            val cipher = try {
                keystoreManager.createEncryptCipher()
            } catch (e: Exception) {
                VaultCrypto.wipe(dek)
                onError("Could not initialize hardware keystore: ${e.localizedMessage}")
                return
            }

            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val authCipher = result.cryptoObject?.cipher
                        if (authCipher == null) {
                            VaultCrypto.wipe(dek)
                            onError("Biometric cipher was unavailable")
                            return
                        }
                        scope.launch {
                            var callbackCopy: ByteArray? = null
                            try {
                                val wrapped = withContext(Dispatchers.Default) {
                                    keystoreManager.wrapDekWithAuthenticatedCipher(dek, authCipher)
                                }
                                persistSealedDek(dek, wrapped, usesDeviceFallback = false, timeoutMs, startSession)
                                callbackCopy = dek.copyOf()
                                onUnlocked(callbackCopy)
                            } catch (e: Exception) {
                                onError("Failed to seal vault key: ${e.localizedMessage}")
                            } finally {
                                VaultCrypto.wipe(callbackCopy)
                                VaultCrypto.wipe(dek)
                            }
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        VaultCrypto.wipe(dek)
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            onError(errString.toString())
                        }
                    }
                }
            )

            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText("Cancel")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build()

            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        } else if (canUseDeviceCredential()) {
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        scope.launch {
                            var callbackCopy: ByteArray? = null
                            try {
                                val wrapped = withContext(Dispatchers.Default) {
                                    keystoreManager.wrapDekWithDeviceKey(dek)
                                }
                                persistSealedDek(dek, wrapped, usesDeviceFallback = true, timeoutMs, startSession)
                                callbackCopy = dek.copyOf()
                                onUnlocked(callbackCopy)
                            } catch (e: Exception) {
                                onError("Failed to seal vault key: ${e.localizedMessage}")
                            } finally {
                                VaultCrypto.wipe(callbackCopy)
                                VaultCrypto.wipe(dek)
                            }
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        VaultCrypto.wipe(dek)
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                            onError(errString.toString())
                        }
                    }
                }
            )

            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()
            prompt.authenticate(promptInfo)
        } else {
            VaultCrypto.wipe(dek)
            onError("Please set up a fingerprint or screen lock in Android Settings first.")
        }
    }

    private fun unwrapExistingDek(
        activity: FragmentActivity,
        scope: CoroutineScope,
        wrappedBytes: ByteArray,
        usesDeviceFallback: Boolean,
        timeoutMs: Long,
        startSession: Boolean,
        title: String,
        subtitle: String,
        onUnlocked: suspend (ByteArray) -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        if (!usesDeviceFallback && canUseStrongBiometrics()) {
            val cipher = try {
                keystoreManager.createDecryptCipher(wrappedBytes)
            } catch (e: KeyPermanentlyInvalidatedException) {
                // Attempt automatic recovery from Block Store E2EE
                scope.launch {
                    val recovered = blockStoreKeyBackup.retrieveDek().getOrNull()
                    if (recovered != null) {
                        keystoreManager.deleteBiometricKey()
                        sealAndUnlockDek(
                            activity = activity,
                            scope = scope,
                            dek = recovered,
                            timeoutMs = timeoutMs,
                            startSession = startSession,
                            title = "Re-seal vault key",
                            subtitle = "Biometric enrollment changed. Verify fingerprint to re-seal.",
                            onUnlocked = onUnlocked,
                            onError = onError
                        )
                    } else {
                        onError("Biometric key invalidated. Restore via Transfer Key QR in Settings.")
                    }
                }
                return
            } catch (e: Exception) {
                onError("Keystore unlock error: ${e.localizedMessage}")
                return
            }

            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val authCipher = result.cryptoObject?.cipher
                        if (authCipher == null) {
                            onError("Biometric cipher was unavailable")
                            return
                        }
                        scope.launch {
                            var dek: ByteArray? = null
                            var callbackCopy: ByteArray? = null
                            try {
                                dek = withContext(Dispatchers.Default) {
                                    keystoreManager.unwrapDekWithAuthenticatedCipher(wrappedBytes, authCipher)
                                }
                                if (startSession) {
                                    sessionManager.unlock(dek, timeoutMs)
                                }
                                callbackCopy = dek.copyOf()
                                onUnlocked(callbackCopy)
                            } catch (e: Exception) {
                                onError("Failed to decrypt vault key: ${e.localizedMessage}")
                            } finally {
                                VaultCrypto.wipe(callbackCopy)
                                VaultCrypto.wipe(dek)
                            }
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            onError(errString.toString())
                        }
                    }
                }
            )

            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText("Cancel")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build()

            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        } else if (canUseDeviceCredential()) {
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        scope.launch {
                            var dek: ByteArray? = null
                            var callbackCopy: ByteArray? = null
                            try {
                                dek = withContext(Dispatchers.Default) {
                                    keystoreManager.unwrapDekWithDeviceKey(wrappedBytes)
                                }
                                if (startSession) {
                                    sessionManager.unlock(dek, timeoutMs)
                                }
                                callbackCopy = dek.copyOf()
                                onUnlocked(callbackCopy)
                            } catch (e: Exception) {
                                onError("Failed to unlock vault key: ${e.localizedMessage}")
                            } finally {
                                VaultCrypto.wipe(callbackCopy)
                                VaultCrypto.wipe(dek)
                            }
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                            onError(errString.toString())
                        }
                    }
                }
            )

            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()

            prompt.authenticate(promptInfo)
        } else {
            onError("No fingerprint or device screen lock available.")
        }
    }

    private suspend fun persistSealedDek(
        dek: ByteArray,
        wrappedDek: ByteArray,
        usesDeviceFallback: Boolean,
        timeoutMs: Long,
        startSession: Boolean
    ) {
        val fingerprint = TransferKeyQrCodec.fingerprintHex(dek)
        preferences.saveWrappedDek(wrappedDek, usesDeviceFallback, fingerprint)
        blockStoreKeyBackup.saveDek(dek)
        if (startSession) {
            sessionManager.unlock(dek, timeoutMs)
        }
    }
}
