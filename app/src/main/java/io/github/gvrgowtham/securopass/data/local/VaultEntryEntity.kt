package io.github.gvrgowtham.securopass.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntrySummary

@Entity(tableName = "vault_entries")
data class VaultEntryEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val category: String,
    val websiteDomain: String,
    val appPackageName: String,
    val encryptedPayload: ByteArray,
    val isFavorite: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null
) {
    fun toSummary(): VaultEntrySummary = VaultEntrySummary(
        id = id,
        title = title,
        category = VaultCategory.fromName(category),
        websiteDomain = websiteDomain,
        appPackageName = appPackageName,
        isFavorite = isFavorite,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VaultEntryEntity) return false
        return id == other.id &&
            title == other.title &&
            category == other.category &&
            websiteDomain == other.websiteDomain &&
            appPackageName == other.appPackageName &&
            encryptedPayload.contentEquals(other.encryptedPayload) &&
            isFavorite == other.isFavorite &&
            createdAtEpochMs == other.createdAtEpochMs &&
            updatedAtEpochMs == other.updatedAtEpochMs &&
            deletedAtEpochMs == other.deletedAtEpochMs
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + websiteDomain.hashCode()
        result = 31 * result + appPackageName.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        result = 31 * result + isFavorite.hashCode()
        result = 31 * result + createdAtEpochMs.hashCode()
        result = 31 * result + updatedAtEpochMs.hashCode()
        result = 31 * result + (deletedAtEpochMs?.hashCode() ?: 0)
        return result
    }
}
