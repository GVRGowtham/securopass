package io.github.gvrgowtham.securopass.security

import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import kotlin.math.roundToInt

enum class HealthIssueKind(val label: String) {
    WEAK("Weak"),
    REUSED("Reused"),
    OLD("Old")
}

/**
 * Password-free audit finding for a single vault entry.
 * Intentionally holds NO plaintext password so health UI state never exposes secrets.
 */
data class VaultHealthEntryIssue(
    val entryId: String,
    val title: String,
    val subtitle: String,
    val category: VaultCategory,
    val issues: Set<HealthIssueKind>,
    val strength: PasswordStrength,
    val reusedCount: Int,
    val ageDays: Long
)

data class VaultHealthReport(
    val totalEntries: Int,
    val score: Int,
    val weakCount: Int,
    val reusedEntryCount: Int,
    val reusedGroupCount: Int,
    val oldCount: Int,
    val healthyCount: Int,
    val flaggedEntries: List<VaultHealthEntryIssue>,
    val analyzedAtEpochMs: Long
) {
    val totalIssueEntryCount: Int get() = flaggedEntries.size
}

/**
 * 100% offline vault password health analyzer.
 * Evaluates strength, cross-entry password reuse, and password age locally with zero network calls.
 */
object VaultHealthAnalyzer {
    const val OLD_PASSWORD_THRESHOLD_DAYS = 180L
    private const val MS_PER_DAY = 86_400_000L

    private val commonWeakPasswords = setOf(
        "password", "password1", "password123", "123456", "12345678", "123456789",
        "1234567890", "qwerty", "qwerty123", "abc123", "letmein", "welcome",
        "admin", "admin123", "iloveyou", "monkey", "dragon", "sunshine",
        "princess", "football", "baseball", "111111", "000000", "passw0rd",
        "p@ssword", "p@ssw0rd", "qwertyuiop", "trustno1", "master"
    )

    fun analyze(
        entries: List<VaultEntryDecrypted>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): VaultHealthReport {
        if (entries.isEmpty()) {
            return VaultHealthReport(
                totalEntries = 0,
                score = 100,
                weakCount = 0,
                reusedEntryCount = 0,
                reusedGroupCount = 0,
                oldCount = 0,
                healthyCount = 0,
                flaggedEntries = emptyList(),
                analyzedAtEpochMs = nowEpochMs
            )
        }

        // Count exact password reuse across non-blank entries
        val passwordFrequency = HashMap<String, Int>(entries.size)
        for (entry in entries) {
            if (entry.password.isNotEmpty()) {
                passwordFrequency[entry.password] = (passwordFrequency[entry.password] ?: 0) + 1
            }
        }
        val reusedGroupCount = passwordFrequency.values.count { it > 1 }

        var weakCount = 0
        var reusedEntryCount = 0
        var oldCount = 0
        var penaltySum = 0.0
        val flagged = mutableListOf<VaultHealthEntryIssue>()

        for (entry in entries) {
            val strength = effectiveStrength(entry.password)
            val isWeak = strength == PasswordStrength.WEAK || strength == PasswordStrength.FAIR
            val reuseCount = if (entry.password.isNotEmpty()) {
                passwordFrequency[entry.password] ?: 1
            } else {
                1
            }
            val isReused = reuseCount > 1

            val effectiveChangedAt = when {
                entry.passwordChangedAtEpochMs > 0L -> entry.passwordChangedAtEpochMs
                entry.updatedAtEpochMs > 0L -> entry.updatedAtEpochMs
                else -> entry.createdAtEpochMs
            }
            val ageDays = ((nowEpochMs - effectiveChangedAt).coerceAtLeast(0L)) / MS_PER_DAY
            val isOld = ageDays >= OLD_PASSWORD_THRESHOLD_DAYS

            val issues = linkedSetOf<HealthIssueKind>()
            var entryPenalty = 0.0
            if (isWeak) {
                issues += HealthIssueKind.WEAK
                weakCount++
                entryPenalty += if (strength == PasswordStrength.WEAK) 1.0 else 0.6
            }
            if (isReused) {
                issues += HealthIssueKind.REUSED
                reusedEntryCount++
                entryPenalty += 0.8
            }
            if (isOld) {
                issues += HealthIssueKind.OLD
                oldCount++
                entryPenalty += 0.3
            }

            penaltySum += entryPenalty.coerceAtMost(1.25)

            if (issues.isNotEmpty()) {
                val subtitle = entry.websiteDomain.ifBlank {
                    entry.appPackageName.ifBlank { entry.category.displayName }
                }
                flagged += VaultHealthEntryIssue(
                    entryId = entry.id,
                    title = entry.title,
                    subtitle = subtitle,
                    category = entry.category,
                    issues = issues,
                    strength = strength,
                    reusedCount = reuseCount,
                    ageDays = ageDays
                )
            }
        }

        val sortedFlagged = flagged.sortedWith(
            compareByDescending<VaultHealthEntryIssue> { severityRank(it) }
                .thenByDescending { it.reusedCount }
                .thenByDescending { it.ageDays }
                .thenBy { it.title.lowercase() }
        )

        val avgPenalty = penaltySum / entries.size.toDouble()
        val rawScore = (100.0 - avgPenalty * 80.0).roundToInt().coerceIn(0, 100)
        // Never show a perfect 100 if at least one issue exists
        val score = if (sortedFlagged.isNotEmpty() && rawScore == 100) 99 else rawScore

        return VaultHealthReport(
            totalEntries = entries.size,
            score = score,
            weakCount = weakCount,
            reusedEntryCount = reusedEntryCount,
            reusedGroupCount = reusedGroupCount,
            oldCount = oldCount,
            healthyCount = entries.size - sortedFlagged.size,
            flaggedEntries = sortedFlagged,
            analyzedAtEpochMs = nowEpochMs
        )
    }

    private fun effectiveStrength(password: String): PasswordStrength {
        if (password.isBlank()) return PasswordStrength.WEAK
        val lowered = password.trim().lowercase()
        if (lowered in commonWeakPasswords) return PasswordStrength.WEAK
        return PasswordGenerator.classifyStrength(password)
    }

    private fun severityRank(issue: VaultHealthEntryIssue): Int {
        var rank = 0
        if (HealthIssueKind.WEAK in issue.issues) rank += if (issue.strength == PasswordStrength.WEAK) 6 else 4
        if (HealthIssueKind.REUSED in issue.issues) rank += 5
        if (HealthIssueKind.OLD in issue.issues) rank += 2
        return rank
    }
}
