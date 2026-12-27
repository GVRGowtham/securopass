package io.github.gvrgowtham.securopass.data.transfer

import io.github.gvrgowtham.securopass.data.VaultRepository
import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted

enum class CsvDuplicateStrategy {
    SKIP,
    OVERWRITE
}

enum class CsvSourceFormat(val label: String) {
    GOOGLE("Google / Chrome"),
    APPLE("Apple Passwords"),
    BITWARDEN("Bitwarden"),
    GENERIC("CSV File")
}

data class CsvCredentialRow(
    val title: String,
    val username: String,
    val loginIdType: LoginIdType,
    val password: String,
    val url: String,
    val websiteDomain: String,
    val appPackageName: String,
    val notes: String,
    val category: VaultCategory
)

data class CsvParseResult(
    val source: CsvSourceFormat,
    val entries: List<CsvCredentialRow>,
    val skippedInvalidRows: Int
)

data class CsvImportSummary(
    val added: Int,
    val overwritten: Int,
    val skippedDuplicates: Int
)

/**
 * Pure-Kotlin RFC-4180 CSV importer & exporter compatible with Google Password Manager,
 * Chrome, Apple Passwords, Bitwarden, Firefox, Edge, and generic password CSV exports.
 */
object PasswordCsvCodec {

    private val ANDROID_URI_REGEX = Regex("^android://[^@]*@([A-Za-z0-9._-]+)(?:/.*)?$", RegexOption.IGNORE_CASE)

    fun parseCsv(rawText: String): CsvParseResult {
        val cleaned = rawText.removePrefix("\uFEFF")
        val rows = parseRawCsvRows(cleaned)
        if (rows.isEmpty()) {
            throw IllegalArgumentException("The selected CSV file is empty.")
        }

        val headersRaw = rows.first().map { it.trim() }
        val headersLower = headersRaw.map { it.lowercase() }

        val idxTitle = findColumn(headersLower, "name", "title", "site", "service", "account")
        val idxUrl = findColumn(headersLower, "url", "login_uri", "origin", "website", "uri", "web address")
        val idxUser = findColumn(headersLower, "username", "login_username", "user", "email", "login", "login_id")
        val idxPass = findColumn(headersLower, "password", "login_password", "pass", "secret")
        val idxNote = findColumn(headersLower, "note", "notes", "extra", "comment", "comments")
        val idxOtp = findColumn(headersLower, "otpauth", "login_totp", "totp")
        val idxType = findColumn(headersLower, "type")

        if (idxPass == -1 && idxUser == -1) {
            throw IllegalArgumentException(
                "Unrecognized CSV format. Expected columns like name, url, username, password."
            )
        }

        val source = detectSource(headersRaw, headersLower)
        val parsedEntries = mutableListOf<CsvCredentialRow>()
        var skippedInvalid = 0

        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.all { it.isBlank() }) continue

            // Skip Bitwarden non-login records (e.g. secure notes / cards) if type column exists
            if (idxType != -1) {
                val rowType = row.cellAt(idxType).trim().lowercase()
                if (rowType.isNotEmpty() && rowType != "login") {
                    skippedInvalid++
                    continue
                }
            }

            val rawTitle = row.cellAt(idxTitle).trim()
            val rawUrl = row.cellAt(idxUrl).trim()
            val username = row.cellAt(idxUser).trim()
            val password = row.cellAt(idxPass)
            val rawNotes = row.cellAt(idxNote).trim()
            val rawOtp = row.cellAt(idxOtp).trim()

            if (password.isEmpty() && username.isEmpty()) {
                skippedInvalid++
                continue
            }

            val (websiteDomain, appPackageName, storedUrl) = parseUrlOrAndroidUri(rawUrl)
            val title = rawTitle.ifBlank {
                deriveTitle(websiteDomain, appPackageName, username)
            }
            val combinedNotes = buildString {
                if (rawNotes.isNotEmpty()) append(rawNotes)
                if (rawOtp.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append("2FA (OTPAuth): ")
                    append(rawOtp)
                }
            }
            val loginIdType = LoginIdType.inferFromValue(username)
            val category = inferCategory(title, websiteDomain, appPackageName)

            parsedEntries += CsvCredentialRow(
                title = title,
                username = username,
                loginIdType = loginIdType,
                password = password,
                url = storedUrl,
                websiteDomain = websiteDomain,
                appPackageName = appPackageName,
                notes = combinedNotes,
                category = category
            )
        }

        return CsvParseResult(
            source = source,
            entries = parsedEntries,
            skippedInvalidRows = skippedInvalid
        )
    }

    /**
     * Exports decrypted vault entries into Google/Chrome-compatible RFC-4180 CSV format.
     */
    fun exportToCsv(entries: List<VaultEntryDecrypted>): String {
        val sb = StringBuilder()
        sb.append("name,url,username,password,note\r\n")
        val sorted = entries.sortedBy { it.title.lowercase() }
        for (entry in sorted) {
            val exportUrl = when {
                entry.url.isNotBlank() -> entry.url
                entry.appPackageName.isNotBlank() -> "android://@${entry.appPackageName}/"
                entry.websiteDomain.isNotBlank() -> "https://${entry.websiteDomain}"
                else -> ""
            }
            sb.append(escapeCsvCell(entry.title)).append(',')
            sb.append(escapeCsvCell(exportUrl)).append(',')
            sb.append(escapeCsvCell(entry.username)).append(',')
            sb.append(escapeCsvCell(entry.password)).append(',')
            sb.append(escapeCsvCell(entry.notes)).append("\r\n")
        }
        return sb.toString()
    }

    /**
     * Stable key used to detect duplicate credentials across existing vault items and imported rows.
     * Matches on (target site/app/title, normalized login ID) so multiple accounts on the same
     * website are preserved as distinct entries.
     */
    fun duplicateKey(
        title: String,
        websiteDomain: String,
        appPackageName: String,
        username: String
    ): String {
        val target = when {
            appPackageName.isNotBlank() -> "app:${appPackageName.trim().lowercase()}"
            websiteDomain.isNotBlank() -> "web:${VaultRepository.normalizeDomain(websiteDomain)}"
            else -> "title:${title.trim().lowercase()}"
        }
        return "$target|${username.trim().lowercase()}"
    }

    internal fun parseUrlOrAndroidUri(rawUrl: String): Triple<String, String, String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return Triple("", "", "")

        val androidMatch = ANDROID_URI_REGEX.matchEntire(trimmed)
        if (androidMatch != null) {
            val pkg = androidMatch.groupValues[1].trim()
            return Triple("", pkg, "")
        }

        val domain = VaultRepository.normalizeDomain(trimmed)
        return Triple(domain, "", trimmed)
    }

    internal fun inferCategory(
        title: String,
        websiteDomain: String,
        appPackageName: String
    ): VaultCategory {
        val haystack = "$title $websiteDomain $appPackageName".lowercase()
        return when {
            WIFI_KEYWORDS.any { haystack.contains(it) } -> VaultCategory.WIFI
            BANKING_KEYWORDS.any { haystack.contains(it) } -> VaultCategory.BANKING
            SOCIAL_KEYWORDS.any { haystack.contains(it) } -> VaultCategory.SOCIAL
            WORK_KEYWORDS.any { haystack.contains(it) } -> VaultCategory.WORK
            else -> VaultCategory.LOGIN
        }
    }

    private fun deriveTitle(
        websiteDomain: String,
        appPackageName: String,
        username: String
    ): String {
        if (websiteDomain.isNotBlank()) {
            val base = websiteDomain.substringBefore('.')
            return base.replaceFirstChar { it.uppercaseChar() }.ifBlank { websiteDomain }
        }
        if (appPackageName.isNotBlank()) {
            val segment = appPackageName.split('.').lastOrNull { it.isNotBlank() && it != "android" && it != "app" }
                ?: appPackageName
            return segment.replaceFirstChar { it.uppercaseChar() }
        }
        return username.ifBlank { "Untitled" }
    }

    private fun detectSource(headersRaw: List<String>, headersLower: List<String>): CsvSourceFormat {
        return when {
            "login_uri" in headersLower || "login_password" in headersLower -> CsvSourceFormat.BITWARDEN
            "otpauth" in headersLower || (headersRaw.contains("Title") && headersRaw.contains("URL")) ->
                CsvSourceFormat.APPLE
            "name" in headersLower && "url" in headersLower && "password" in headersLower ->
                CsvSourceFormat.GOOGLE
            else -> CsvSourceFormat.GENERIC
        }
    }

    private fun findColumn(headersLower: List<String>, vararg candidates: String): Int {
        for (candidate in candidates) {
            val index = headersLower.indexOf(candidate)
            if (index != -1) return index
        }
        return -1
    }

    private fun List<String>.cellAt(index: Int): String =
        if (index in indices) this[index] else ""

    internal fun escapeCsvCell(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuoting) return value
        return buildString(value.length + 4) {
            append('"')
            for (ch in value) {
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }

    /**
     * Strict RFC-4180 CSV parser supporting quoted commas, escaped double quotes (""),
     * multiline quoted fields, and both CRLF and LF line endings.
     */
    internal fun parseRawCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    field.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(ch)
                        }
                        i++
                    }
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                        if (i + 1 < len && text[i + 1] == '\n') i += 2 else i++
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                        i++
                    }
                    else -> {
                        field.append(ch)
                        i++
                    }
                }
            }
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }

        return rows
    }

    private val WIFI_KEYWORDS = listOf("wi-fi", "wifi", "router", "hotspot", "jiofiber", "broadband")
    private val BANKING_KEYWORDS = listOf(
        "bank", "hdfc", "icici", "sbi", "axis", "kotak", "paypal", "stripe", "chase",
        "amex", "zerodha", "groww", "paytm", "phonepe", "cred", "finance", "wallet", "upi"
    )
    private val SOCIAL_KEYWORDS = listOf(
        "instagram", "facebook", "twitter", "x.com", "reddit", "linkedin", "discord",
        "telegram", "whatsapp", "snapchat", "youtube", "tiktok", "pinterest", "threads"
    )
    private val WORK_KEYWORDS = listOf(
        "github", "gitlab", "jira", "slack", "notion", "linear", "figma", "aws",
        "cloud.google", "azure", "microsoft", "office", "zoom", "atlassian", "okta"
    )
}
