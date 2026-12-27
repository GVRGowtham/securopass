package io.github.gvrgowtham.securopass.data.model

import kotlinx.serialization.Serializable

enum class VaultCategory(val displayName: String) {
    LOGIN("Logins"),
    BANKING("Banking"),
    SOCIAL("Social"),
    WORK("Work"),
    WIFI("Wi-Fi"),
    OTHER("Other");

    companion object {
        fun fromName(name: String): VaultCategory =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: LOGIN
    }
}

enum class LoginIdType(
    val chipLabel: String,
    val fieldLabel: String,
    val placeholder: String
) {
    EMAIL("Email", "Email", "name@example.com"),
    PHONE("Phone", "Phone number", "+91 98765 43210"),
    USERNAME("Username", "Username", "your_handle");

    companion object {
        fun fromNameOrNull(name: String?): LoginIdType? =
            name?.let { n -> entries.firstOrNull { it.name.equals(n, ignoreCase = true) } }

        /**
         * Infers the most natural identifier type for legacy entries or Autofill-saved logins.
         */
        fun inferFromValue(value: String): LoginIdType {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) return EMAIL
            if (trimmed.contains("@") && trimmed.contains(".")) return EMAIL
            val digitsOnly = trimmed.filter { it.isDigit() }
            val allowedPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
            if (allowedPhoneChars && digitsOnly.length in 7..15) return PHONE
            return USERNAME
        }
    }
}

/**
 * Previous password snapshot stored strictly inside the encrypted [VaultSecretPayload].
 */
@Serializable
data class PasswordHistoryEntry(
    val password: String,
    val changedAtEpochMs: Long
)

object PasswordHistoryPolicy {
    const val MAX_HISTORY_ENTRIES = 5

    data class PasswordChangeResult(
        val passwordChangedAtEpochMs: Long,
        val history: List<PasswordHistoryEntry>
    )

    /**
     * Records [previousPassword] into history only when the password actually changed,
     * preserving the existing [previousChangedAtEpochMs] when only metadata (title/notes/URL)
     * was edited.
     */
    fun applyChange(
        previousPassword: String?,
        newPassword: String,
        previousHistory: List<PasswordHistoryEntry>,
        previousChangedAtEpochMs: Long,
        fallbackChangedAtEpochMs: Long,
        nowEpochMs: Long,
        maxEntries: Int = MAX_HISTORY_ENTRIES
    ): PasswordChangeResult {
        if (previousPassword == null) {
            return PasswordChangeResult(
                passwordChangedAtEpochMs = nowEpochMs,
                history = previousHistory.take(maxEntries)
            )
        }
        if (previousPassword == newPassword) {
            val effectiveChangedAt = if (previousChangedAtEpochMs > 0L) {
                previousChangedAtEpochMs
            } else {
                fallbackChangedAtEpochMs
            }
            return PasswordChangeResult(
                passwordChangedAtEpochMs = effectiveChangedAt,
                history = previousHistory.take(maxEntries)
            )
        }
        val updatedHistory = buildList {
            if (previousPassword.isNotBlank()) {
                add(PasswordHistoryEntry(password = previousPassword, changedAtEpochMs = nowEpochMs))
            }
            for (item in previousHistory) {
                if (size >= maxEntries) break
                if (item.password.isNotBlank() && (isEmpty() || last().password != item.password)) {
                    add(item)
                }
            }
        }
        return PasswordChangeResult(
            passwordChangedAtEpochMs = nowEpochMs,
            history = updatedHistory
        )
    }
}

/**
 * Sensitive fields stored strictly as AES-256-GCM ciphertext inside Room and Drive backups.
 * Optional fields default to empty/0 for full backward compatibility with earlier blobs.
 */
@Serializable
data class VaultSecretPayload(
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val notes: String = "",
    val loginIdType: String = "",
    val passwordChangedAtEpochMs: Long = 0L,
    val passwordHistory: List<PasswordHistoryEntry> = emptyList()
)

/**
 * Non-secret metadata visible in the vault list before biometric unlock,
 * and used by AutofillService to match target apps/domains prior to revealing secrets.
 */
data class VaultEntrySummary(
    val id: String,
    val title: String,
    val category: VaultCategory,
    val websiteDomain: String,
    val appPackageName: String,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

/**
 * Fully decrypted credential held only transiently in UI/Autofill during an active unlock session.
 */
data class VaultEntryDecrypted(
    val id: String,
    val title: String,
    val category: VaultCategory,
    val websiteDomain: String,
    val appPackageName: String,
    val username: String,
    val loginIdType: LoginIdType = LoginIdType.inferFromValue(username),
    val password: String,
    val url: String,
    val notes: String,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val passwordChangedAtEpochMs: Long = updatedAtEpochMs,
    val passwordHistory: List<PasswordHistoryEntry> = emptyList()
)

/**
 * Serializable record included inside the opaque AES-256-GCM Drive backup blob.
 * Tombstones (deletedAtEpochMs != null) enable conflict-free Last-Write-Wins merges.
 */
@Serializable
data class VaultBackupRecord(
    val id: String,
    val title: String,
    val category: String,
    val websiteDomain: String,
    val appPackageName: String,
    val encryptedPayloadBase64: String,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null
)

@Serializable
data class VaultBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val records: List<VaultBackupRecord>
)
