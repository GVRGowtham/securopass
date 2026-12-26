package io.github.gvrgowtham.securopass.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [VaultEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SecuroDatabase : RoomDatabase() {
    abstract fun vaultEntryDao(): VaultEntryDao

    companion object {
        private const val DB_NAME = "securopass_vault.db"

        fun build(context: Context): SecuroDatabase =
            Room.databaseBuilder(context.applicationContext, SecuroDatabase::class.java, DB_NAME)
                .fallbackToDestructiveMigration()
                .build()
    }
}
