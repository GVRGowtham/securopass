package io.github.gvrgowtham.securopass.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultEntryDao {
    @Query("SELECT * FROM vault_entries WHERE deletedAtEpochMs IS NULL ORDER BY isFavorite DESC, LOWER(title) ASC")
    fun observeActiveEntries(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries WHERE deletedAtEpochMs IS NULL ORDER BY isFavorite DESC, LOWER(title) ASC")
    suspend fun getActiveEntries(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries")
    suspend fun getAllIncludingDeleted(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries WHERE id = :id AND deletedAtEpochMs IS NULL LIMIT 1")
    suspend fun getById(id: String): VaultEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: VaultEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<VaultEntryEntity>)

    @Query("UPDATE vault_entries SET deletedAtEpochMs = :deletedAt, updatedAtEpochMs = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("UPDATE vault_entries SET isFavorite = :isFavorite, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long)
}
