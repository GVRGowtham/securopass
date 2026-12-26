package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.autofill.CredentialMatcher
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialMatcherTest {

    private fun entry(
        id: String,
        title: String,
        domain: String = "",
        pkg: String = "",
        fav: Boolean = false
    ) = VaultEntrySummary(
        id = id,
        title = title,
        category = VaultCategory.LOGIN,
        websiteDomain = domain,
        appPackageName = pkg,
        isFavorite = fav,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L
    )

    @Test
    fun findMatches_prioritizesExactDomainAndSubdomainMatch() {
        val entries = listOf(
            entry("1", "GitHub Main", domain = "github.com"),
            entry("2", "GitHub Gist", domain = "gist.github.com"),
            entry("3", "Unrelated Bank", domain = "hdfcbank.co.in")
        )

        val matches = CredentialMatcher.findMatches(
            entries = entries,
            webDomain = "https://gist.github.com/login",
            appPackageName = "com.android.chrome"
        )

        assertEquals(listOf("2", "1"), matches.map { it.id })
    }

    @Test
    fun findMatches_matchesNativeAndroidPackageName() {
        val entries = listOf(
            entry("1", "Reddit App", domain = "reddit.com", pkg = "com.reddit.frontpage"),
            entry("2", "Slack", domain = "slack.com", pkg = "com.Slack")
        )

        val matches = CredentialMatcher.findMatches(
            entries = entries,
            webDomain = null,
            appPackageName = "com.reddit.frontpage"
        )

        assertEquals(1, matches.size)
        assertEquals("1", matches.first().id)
    }

    @Test
    fun registrableDomain_handlesTwoLevelCountrySlds() {
        assertTrue(CredentialMatcher.domainsShareRoot("netbanking.hdfcbank.co.in", "www.hdfcbank.co.in"))
        assertTrue(!CredentialMatcher.domainsShareRoot("a.co.in", "b.co.in"))
    }
}
