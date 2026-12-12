package com.example.data.repository

import com.example.data.local.DictionaryRuleDao
import com.example.data.local.DictionaryRuleEntity
import com.example.data.local.DownloadedModelDao
import com.example.data.local.DownloadedModelEntity
import com.example.data.local.TranscriptionDao
import com.example.data.local.TranscriptionEntryEntity
import com.example.data.model.DictionaryRuleType
import com.example.data.model.SherpaModelArchitecture
import com.example.data.model.SpeechEngineType
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.model.TextPolishTransform
import com.example.data.preferences.KeyboardPreferences
import com.example.data.preferences.KeyboardPreferencesRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class DictationStats(
    val totalWords: Int = 0,
    val totalSessions: Int = 0,
    val averageWpm: Int = 0
)

class HandyKeyRepository(
    private val transcriptionDao: TranscriptionDao,
    private val downloadedModelDao: DownloadedModelDao,
    private val dictionaryRuleDao: DictionaryRuleDao,
    val preferences: KeyboardPreferencesRepository
) {
    val allTranscriptions: Flow<List<TranscriptionEntryEntity>> = transcriptionDao.observeAll()
    val recentTranscriptions: Flow<List<TranscriptionEntryEntity>> = transcriptionDao.observeRecent(20)
    val downloadedModels: Flow<Map<String, DownloadedModelEntity>> =
        downloadedModelDao.observeAll().map { list -> list.associateBy { it.modelId } }
    val customImportedModels: Flow<List<SpeechModelSpec>> =
        downloadedModels.map { map ->
            val builtinIds = SpeechModelCatalog.allModels.map { it.id }.toSet()
            map.values
                .filter { it.modelId !in builtinIds }
                .mapNotNull { it.toCustomModelSpecOrNull() }
        }
    val dictionaryRules: Flow<List<DictionaryRuleEntity>> = dictionaryRuleDao.observeAll()
    val preferencesFlow: Flow<KeyboardPreferences> = preferences.preferencesFlow

    val dictationStats: Flow<DictationStats> = allTranscriptions.map { entries ->
        if (entries.isEmpty()) {
            DictationStats()
        } else {
            val totalWords = entries.sumOf { it.wordCount }
            val totalDurationMs = entries.sumOf { it.durationMs.coerceAtLeast(1000L) }
            val avgWpm = if (totalDurationMs > 0L) {
                ((totalWords * 60_000.0) / totalDurationMs).toInt().coerceIn(0, 350)
            } else {
                0
            }
            DictationStats(
                totalWords = totalWords,
                totalSessions = entries.size,
                averageWpm = avgWpm
            )
        }
    }

    suspend fun resolveModelSpec(modelId: String): SpeechModelSpec {
        val customSpecs = customImportedModels.first()
        return SpeechModelCatalog.findById(modelId, customSpecs)
    }

    suspend fun recordTranscription(
        rawText: String,
        finalText: String,
        transform: TextPolishTransform,
        modelId: String,
        modelDisplayName: String,
        durationMs: Long
    ): Long {
        val words = countWords(finalText)
        return transcriptionDao.insert(
            TranscriptionEntryEntity(
                rawText = rawText,
                finalText = finalText,
                appliedTransform = transform.name,
                modelId = modelId,
                modelDisplayName = modelDisplayName,
                wordCount = words,
                durationMs = durationMs
            )
        )
    }

    suspend fun updateTranscriptionText(id: Long, updatedText: String, transform: TextPolishTransform) {
        transcriptionDao.updateText(
            id = id,
            finalText = updatedText,
            transform = transform.name,
            wordCount = countWords(updatedText)
        )
    }

    suspend fun setTranscriptionPinned(id: Long, pinned: Boolean) {
        transcriptionDao.setPinned(id, pinned)
    }

    suspend fun deleteTranscription(id: Long) {
        transcriptionDao.deleteById(id)
    }

    suspend fun clearAllTranscriptions() {
        transcriptionDao.clearAll()
    }

    suspend fun getVerifiedLocalModelPath(modelId: String): String? {
        val record = downloadedModelDao.getById(modelId) ?: return null
        val dir = File(record.localDirectoryPath)
        val missingOnnxExternal = com.example.speech.OnnxExternalDataInspector.findMissingExternalDataFiles(dir)
        return if (dir.exists() && dir.isDirectory && !dir.listFiles().isNullOrEmpty() && missingOnnxExternal.isEmpty()) {
            dir.absolutePath
        } else {
            downloadedModelDao.deleteById(modelId)
            null
        }
    }

    suspend fun auditDownloadedModels() {
        val deprecatedIds = setOf(
            "hf_cohere_transcribe_2_nano_int4",
            "hf_cohere_transcribe_2_nano_int8"
        )
        val all = downloadedModels.first()
        for ((modelId, record) in all) {
            val dir = File(record.localDirectoryPath)
            val missing = com.example.speech.OnnxExternalDataInspector.findMissingExternalDataFiles(dir)
            if (modelId in deprecatedIds || !dir.exists() || !dir.isDirectory || dir.listFiles().isNullOrEmpty() || missing.isNotEmpty()) {
                if (modelId in deprecatedIds) {
                    runCatching { dir.deleteRecursively() }
                }
                downloadedModelDao.deleteById(modelId)
            }
        }
        val activeId = preferencesFlow.first().activeModelId
        if (activeId in deprecatedIds) {
            val remainingLocal = downloadedModels.first().keys.firstOrNull()
            preferences.setActiveModelId(remainingLocal ?: SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN)
        }
    }

    suspend fun markModelDownloaded(
        modelId: String,
        directoryPath: String,
        sizeBytes: Long,
        displayName: String? = null,
        engineType: SpeechEngineType? = null,
        sherpaArchitecture: SherpaModelArchitecture? = null,
        huggingFaceRepo: String? = null,
        languageCode: String = "en-US"
    ) {
        downloadedModelDao.upsert(
            DownloadedModelEntity(
                modelId = modelId,
                localDirectoryPath = directoryPath,
                sizeBytes = sizeBytes,
                displayName = displayName,
                engineType = engineType?.name,
                sherpaArchitecture = sherpaArchitecture?.name,
                huggingFaceRepo = huggingFaceRepo,
                languageCode = languageCode
            )
        )
    }

    suspend fun removeDownloadedModelRecord(modelId: String) {
        downloadedModelDao.deleteById(modelId)
    }

    suspend fun getEnabledDictionaryRules(): List<DictionaryRuleEntity> =
        dictionaryRuleDao.getEnabledRules()

    suspend fun addDictionaryRule(
        spokenTrigger: String,
        replacementText: String,
        ruleType: DictionaryRuleType
    ) {
        dictionaryRuleDao.insert(
            DictionaryRuleEntity(
                spokenTrigger = spokenTrigger.trim(),
                replacementText = replacementText.trim(),
                ruleType = ruleType.name
            )
        )
    }

    suspend fun setDictionaryRuleEnabled(id: Long, enabled: Boolean) {
        dictionaryRuleDao.setEnabled(id, enabled)
    }

    suspend fun deleteDictionaryRule(id: Long) {
        dictionaryRuleDao.deleteById(id)
    }

    companion object {
        fun countWords(text: String): Int =
            text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }
}
