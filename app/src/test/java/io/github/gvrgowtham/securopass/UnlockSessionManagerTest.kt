package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.security.UnlockSessionManager
import io.github.gvrgowtham.securopass.security.UnlockSessionState
import io.github.gvrgowtham.securopass.security.VaultCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockSessionManagerTest {

    @Test
    fun unlock_cachesDekForFiveMinutesThenExpires() {
        var fakeClock = 1_000L
        val manager = UnlockSessionManager(
            clockElapsedMs = { fakeClock },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        val dek = VaultCrypto.generateDek()

        manager.unlock(dek, UnlockSessionManager.DEFAULT_TIMEOUT_MS)
        assertTrue(manager.isUnlocked())
        assertTrue(manager.state.value is UnlockSessionState.Unlocked)

        val copy = manager.getActiveDekCopy()!!
        assertArrayEquals(dek, copy)

        // Mutating caller copy must not corrupt internal cached key
        copy[0] = (copy[0].toInt() xor 0xFF).toByte()
        assertArrayEquals(dek, manager.getActiveDekCopy())

        // Still unlocked at 4m 59s
        fakeClock += (5 * 60_000L) - 1_000L
        assertTrue(manager.isUnlocked())

        // Expires at 5m 00s
        fakeClock += 1_000L
        assertFalse(manager.isUnlocked())
        assertNull(manager.getActiveDekCopy())
        assertTrue(manager.state.value is UnlockSessionState.Locked)
    }

    @Test
    fun lockNowAndImmediateMode_preventKeyCaching() {
        val manager = UnlockSessionManager(clockElapsedMs = { 5_000L })
        val dek = VaultCrypto.generateDek()

        manager.unlock(dek, UnlockSessionManager.TIMEOUT_IMMEDIATE_MS)
        assertFalse(manager.isUnlocked())
        assertNull(manager.getActiveDekCopy())

        manager.unlock(dek, UnlockSessionManager.TIMEOUT_1_MIN_MS)
        assertTrue(manager.isUnlocked())
        manager.lockNow()
        assertFalse(manager.isUnlocked())
        assertNull(manager.getActiveDekCopy())
    }
}
