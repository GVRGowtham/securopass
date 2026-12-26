package io.github.gvrgowtham.securopass.autofill

import io.github.gvrgowtham.securopass.data.VaultRepository
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary

/**
 * Pure matching engine pairing an Android Autofill request (webDomain and/or appPackageName)
 * against non-secret local vault metadata prior to biometric decryption.
 */
object CredentialMatcher {

    fun findMatches(
        entries: List<VaultEntrySummary>,
        webDomain: String?,
        appPackageName: String?
    ): List<VaultEntrySummary> {
        val targetDomain = webDomain?.let { VaultRepository.normalizeDomain(it) }.orEmpty()
        val targetPkg = appPackageName?.trim().orEmpty()

        val scored = entries.mapNotNull { entry ->
            val score = matchScore(entry, targetDomain, targetPkg)
            if (score > 0) entry to score else null
        }

        return scored
            .sortedWith(
                compareByDescending<Pair<VaultEntrySummary, Int>> { it.second }
                    .thenByDescending { it.first.isFavorite }
                    .thenBy { it.first.title.lowercase() }
            )
            .map { it.first }
    }

    internal fun matchScore(
        entry: VaultEntrySummary,
        targetDomain: String,
        targetPkg: String
    ): Int {
        var score = 0

        if (targetDomain.isNotEmpty() && entry.websiteDomain.isNotEmpty()) {
            val entryDomain = VaultRepository.normalizeDomain(entry.websiteDomain)
            when {
                entryDomain == targetDomain -> score += 100
                domainsShareRoot(entryDomain, targetDomain) -> score += 70
            }
        }

        if (targetPkg.isNotEmpty() && entry.appPackageName.isNotEmpty()) {
            if (entry.appPackageName.equals(targetPkg, ignoreCase = true)) {
                score += 90
            }
        }

        // Fallback heuristic: match app package segment against entry title/domain when no explicit pkg set
        if (score == 0 && targetDomain.isNotEmpty()) {
            val rootLabel = extractRegistrableDomain(targetDomain).substringBefore('.')
            if (rootLabel.length >= 3 && entry.title.lowercase().contains(rootLabel)) {
                score += 25
            }
        }

        return score
    }

    internal fun domainsShareRoot(domainA: String, domainB: String): Boolean {
        if (domainA.isEmpty() || domainB.isEmpty()) return false
        val rootA = extractRegistrableDomain(domainA)
        val rootB = extractRegistrableDomain(domainB)
        return rootA.isNotEmpty() && rootA == rootB
    }

    internal fun extractRegistrableDomain(host: String): String {
        val clean = VaultRepository.normalizeDomain(host)
        val parts = clean.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return clean
        // Handle common 2-part public suffixes (co.uk, com.au, co.in, etc.)
        val secondLast = parts[parts.size - 2]
        val last = parts.last()
        return if (last.length == 2 && secondLast in TWO_LEVEL_SLDS && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    private val TWO_LEVEL_SLDS = setOf("co", "com", "org", "net", "gov", "edu", "ac")
}
