package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.SherpaModelArchitecture
import com.example.data.model.SpeechEngineType
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelSpec

@Entity(tableName = "transcription_entries")
data class TranscriptionEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rawText: String,
    val finalText: String,
    val appliedTransform: String,
    val modelId: String,
    val modelDisplayName: String,
    val wordCount: Int,
    val durationMs: Long,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_models")
data class DownloadedModelEntity(
    @PrimaryKey val modelId: String,
    val localDirectoryPath: String,
    val sizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis(),
    val displayName: String? = null,
    val engineType: String? = null,
    val sherpaArchitecture: String? = null,
    val huggingFaceRepo: String? = null,
    val languageCode: String = SpeechLanguageCatalog.AUTO
) {
    fun toCustomModelSpecOrNull(): SpeechModelSpec? {
        if (huggingFaceRepo.isNullOrBlank() || displayName.isNullOrBlank()) return null
        val arch = sherpaArchitecture?.let { raw ->
            runCatching { SherpaModelArchitecture.valueOf(raw) }.getOrNull()
        } ?: return null
        val engine = engineType?.let { raw ->
            runCatching { SpeechEngineType.valueOf(raw) }.getOrNull()
        } ?: SpeechEngineType.SHERPA_ONNX
        return SpeechModelSpec(
            id = modelId,
            displayName = displayName,
            shortBadge = "HF-CUSTOM",
            subtitle = "Imported from Hugging Face · $huggingFaceRepo",
            engineType = engine,
            languageCode = languageCode,
            languageLabel = SpeechLanguageCatalog.findByCode(languageCode).displayName,
            sizeMb = (sizeBytes / (1024L * 1024L)).toInt().coerceAtLeast(1),
            sherpaArchitecture = arch,
            huggingFaceRepo = huggingFaceRepo
        )
    }
}

@Entity(tableName = "dictionary_rules")
data class DictionaryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val spokenTrigger: String,
    val replacementText: String,
    val ruleType: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
