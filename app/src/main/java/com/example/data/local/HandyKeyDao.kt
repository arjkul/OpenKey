package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionDao {
    @Query("SELECT * FROM transcription_entries ORDER BY isPinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<TranscriptionEntryEntity>>

    @Query("SELECT * FROM transcription_entries ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 25): Flow<List<TranscriptionEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TranscriptionEntryEntity): Long

    @Query("UPDATE transcription_entries SET finalText = :finalText, appliedTransform = :transform, wordCount = :wordCount WHERE id = :id")
    suspend fun updateText(id: Long, finalText: String, transform: String, wordCount: Int)

    @Query("UPDATE transcription_entries SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM transcription_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transcription_entries")
    suspend fun clearAll()
}

@Dao
interface DownloadedModelDao {
    @Query("SELECT * FROM downloaded_models ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<DownloadedModelEntity>>

    @Query("SELECT * FROM downloaded_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): DownloadedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedModelEntity)

    @Query("DELETE FROM downloaded_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}

@Dao
interface DictionaryRuleDao {
    @Query("SELECT * FROM dictionary_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DictionaryRuleEntity>>

    @Query("SELECT * FROM dictionary_rules WHERE isEnabled = 1")
    suspend fun getEnabledRules(): List<DictionaryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: DictionaryRuleEntity): Long

    @Update
    suspend fun update(rule: DictionaryRuleEntity)

    @Query("UPDATE dictionary_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM dictionary_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
