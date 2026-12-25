package io.github.gvrgowtham.umbrapass.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [VaultEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class UmbraDatabase : RoomDatabase() {
    abstract fun vaultEntryDao(): VaultEntryDao

    companion object {
        private const val DB_NAME = "umbrapass_vault.db"

        fun build(context: Context): UmbraDatabase =
            Room.databaseBuilder(context.applicationContext, UmbraDatabase::class.java, DB_NAME)
                .fallbackToDestructiveMigration()
                .build()
    }
}
