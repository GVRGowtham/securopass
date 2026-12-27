package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.data.model.PasswordHistoryEntry
import io.github.gvrgowtham.securopass.data.model.PasswordHistoryPolicy
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.data.model.VaultSecretPayload
import io.github.gvrgowtham.securopass.security.HealthIssueKind
import io.github.gvrgowtham.securopass.security.VaultHealthAnalyzer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultHealthAndHistoryTest {

    private val dayMs = 86_400_000L
    private val now = 1_800_000_000_000L

    @Test
    fun passwordHistory_recordsChangesCapsAtFiveAndPreservesTimestampOnMetadataEdit() {
        var history = emptyList<PasswordHistoryEntry>()
        var changedAt = 0L

        // Initial creation
        val created = PasswordHistoryPolicy.applyChange(
            previousPassword = null,
            newPassword = "pw-0",
            previousHistory = history,
            previousChangedAtEpochMs = changedAt,
            fallbackChangedAtEpochMs = 1_000L,
            nowEpochMs = 1_000L
        )
        assertEquals(1_000L, created.passwordChangedAtEpochMs)
        assertTrue(created.history.isEmpty())
        history = created.history
        changedAt = created.passwordChangedAtEpochMs

        // Metadata-only edit (same password) must NOT alter changedAt or add history
        val metadataEdit = PasswordHistoryPolicy.applyChange(
            previousPassword = "pw-0",
            newPassword = "pw-0",
            previousHistory = history,
            previousChangedAtEpochMs = changedAt,
            fallbackChangedAtEpochMs = 1_000L,
            nowEpochMs = 5_000L
        )
        assertEquals(1_000L, metadataEdit.passwordChangedAtEpochMs)
        assertTrue(metadataEdit.history.isEmpty())

        // Rotate password 7 times — should keep only the 5 most recent previous passwords
        var currentPassword = "pw-0"
        for (i in 1..7) {
            val nextPassword = "pw-$i"
            val t = 10_000L + i * 1_000L
            val result = PasswordHistoryPolicy.applyChange(
                previousPassword = currentPassword,
                newPassword = nextPassword,
                previousHistory = history,
                previousChangedAtEpochMs = changedAt,
                fallbackChangedAtEpochMs = 1_000L,
                nowEpochMs = t
            )
            currentPassword = nextPassword
            history = result.history
            changedAt = result.passwordChangedAtEpochMs
        }

        assertEquals(PasswordHistoryPolicy.MAX_HISTORY_ENTRIES, history.size)
        assertEquals(listOf("pw-6", "pw-5", "pw-4", "pw-3", "pw-2"), history.map { it.password })
        assertEquals(17_000L, changedAt)
    }

    @Test
    fun legacySecretPayloadJson_decodesCleanlyWithDefaultHistoryAndTimestamp() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"username":"alex@example.com","password":"secret","url":"https://a.com","notes":""}"""
        val decoded = json.decodeFromString<VaultSecretPayload>(legacyJson)
        assertEquals("alex@example.com", decoded.username)
        assertEquals(0L, decoded.passwordChangedAtEpochMs)
        assertTrue(decoded.passwordHistory.isEmpty())
    }

    @Test
    fun healthAnalyzer_detectsWeakReusedAndOldPasswordsOffline() {
        val entries = listOf(
            entry("1", "GitHub", "K9#mP2!vX7@qR4\$zL8&n", changedAt = now - 10 * dayMs),
            entry("2", "WeakBank", "password123", changedAt = now - 5 * dayMs),
            entry("3", "ShopA", "Tr0ub4dor&Unique!99X", changedAt = now - 20 * dayMs),
            entry("4", "ShopB", "Tr0ub4dor&Unique!99X", changedAt = now - 20 * dayMs),
            entry("5", "OldMail", "V7!kN2#pQ9\$xW4@mR6&z", changedAt = now - 210 * dayMs)
        )

        val report = VaultHealthAnalyzer.analyze(entries, nowEpochMs = now)

        assertEquals(5, report.totalEntries)
        assertEquals(1, report.healthyCount)
        assertEquals(1, report.weakCount)
        assertEquals(2, report.reusedEntryCount)
        assertEquals(1, report.reusedGroupCount)
        assertEquals(1, report.oldCount)
        assertEquals(4, report.flaggedEntries.size)
        assertTrue(report.score in 1..99)

        val byId = report.flaggedEntries.associateBy { it.entryId }
        assertEquals(setOf(HealthIssueKind.WEAK), byId["2"]?.issues)
        assertEquals(setOf(HealthIssueKind.REUSED), byId["3"]?.issues)
        assertEquals(2, byId["3"]?.reusedCount)
        assertEquals(setOf(HealthIssueKind.OLD), byId["5"]?.issues)
        assertEquals(210L, byId["5"]?.ageDays)
    }

    @Test
    fun healthAnalyzer_allHealthyVaultScores100() {
        val entries = listOf(
            entry("1", "Alpha", "K9#mP2!vX7@qR4\$zL8&n", changedAt = now - 5 * dayMs),
            entry("2", "Beta", "amber-falcon-harbor-quartz-47", changedAt = now - 30 * dayMs)
        )
        val report = VaultHealthAnalyzer.analyze(entries, nowEpochMs = now)
        assertEquals(100, report.score)
        assertEquals(2, report.healthyCount)
        assertTrue(report.flaggedEntries.isEmpty())
    }

    private fun entry(
        id: String,
        title: String,
        password: String,
        changedAt: Long
    ) = VaultEntryDecrypted(
        id = id,
        title = title,
        category = VaultCategory.LOGIN,
        websiteDomain = "${title.lowercase()}.example.com",
        appPackageName = "",
        username = "user@example.com",
        password = password,
        url = "https://${title.lowercase()}.example.com",
        notes = "",
        isFavorite = false,
        createdAtEpochMs = changedAt,
        updatedAtEpochMs = changedAt,
        passwordChangedAtEpochMs = changedAt
    )
}
