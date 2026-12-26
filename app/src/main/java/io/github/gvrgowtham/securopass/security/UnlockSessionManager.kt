package io.github.gvrgowtham.securopass.security

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UnlockSessionState {
    data object Locked : UnlockSessionState
    data class Unlocked(
        val remainingSeconds: Long,
        val expiresAtElapsedMs: Long
    ) : UnlockSessionState
}

/**
 * Holds the unwrapped 256-bit DEK strictly in volatile memory for a bounded unlock window
 * (default 5 minutes) after biometric verification, enabling smooth multi-login workflows
 * while automatically wiping the key bytes on expiry, manual lock, or screen-off.
 */
class UnlockSessionManager(
    private val clockElapsedMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val lock = Any()
    private var activeDek: ByteArray? = null
    private var expiresAtMs: Long = 0L
    private var countdownJob: Job? = null

    private val _state = MutableStateFlow<UnlockSessionState>(UnlockSessionState.Locked)
    val state: StateFlow<UnlockSessionState> = _state.asStateFlow()

    /**
     * Activates an unlocked session for [durationMs].
     * If [durationMs] <= 0 ("Immediate" mode), the key is NOT cached beyond the single call.
     */
    fun unlock(dek: ByteArray, durationMs: Long = DEFAULT_TIMEOUT_MS) {
        require(dek.size == VaultCrypto.KEY_SIZE_BYTES) { "Invalid DEK size" }
        synchronized(lock) {
            VaultCrypto.wipe(activeDek)
            activeDek = null
            countdownJob?.cancel()
            countdownJob = null

            if (durationMs <= 0L) {
                expiresAtMs = 0L
                _state.value = UnlockSessionState.Locked
                return
            }

            activeDek = dek.copyOf()
            val now = clockElapsedMs()
            expiresAtMs = now + durationMs
            _state.value = UnlockSessionState.Unlocked(
                remainingSeconds = (durationMs + 999L) / 1000L,
                expiresAtElapsedMs = expiresAtMs
            )

            countdownJob = scope.launch {
                while (true) {
                    delay(1000L)
                    val remaining = synchronized(lock) {
                        if (activeDek == null) return@launch
                        val remMs = expiresAtMs - clockElapsedMs()
                        if (remMs <= 0L) {
                            clearLocked()
                            return@launch
                        }
                        (remMs + 999L) / 1000L
                    }
                    _state.value = UnlockSessionState.Unlocked(
                        remainingSeconds = remaining,
                        expiresAtElapsedMs = expiresAtMs
                    )
                }
            }
        }
    }

    /**
     * Returns a defensive copy of the active DEK if the session is unlocked and unexpired.
     * Caller MUST wipe the returned array after use.
     */
    fun getActiveDekCopy(): ByteArray? = synchronized(lock) {
        val current = activeDek ?: return null
        if (clockElapsedMs() >= expiresAtMs) {
            clearLocked()
            return null
        }
        current.copyOf()
    }

    fun isUnlocked(): Boolean = synchronized(lock) {
        if (activeDek == null) return false
        if (clockElapsedMs() >= expiresAtMs) {
            clearLocked()
            return false
        }
        true
    }

    fun lockNow() {
        synchronized(lock) {
            clearLocked()
        }
    }

    private fun clearLocked() {
        countdownJob?.cancel()
        countdownJob = null
        VaultCrypto.wipe(activeDek)
        activeDek = null
        expiresAtMs = 0L
        _state.value = UnlockSessionState.Locked
    }

    companion object {
        const val TIMEOUT_IMMEDIATE_MS = 0L
        const val TIMEOUT_1_MIN_MS = 60_000L
        const val DEFAULT_TIMEOUT_MS = 5 * 60_000L
        const val TIMEOUT_15_MIN_MS = 15 * 60_000L
    }
}
