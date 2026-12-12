package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TranscriptionEntryEntity::class,
        DownloadedModelEntity::class,
        DictionaryRuleEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class HandyKeyDatabase : RoomDatabase() {
    abstract fun transcriptionDao(): TranscriptionDao
    abstract fun downloadedModelDao(): DownloadedModelDao
    abstract fun dictionaryRuleDao(): DictionaryRuleDao

    companion object {
        @Volatile
        private var instance: HandyKeyDatabase? = null

        fun getInstance(context: Context): HandyKeyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HandyKeyDatabase::class.java,
                    "handykey_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
