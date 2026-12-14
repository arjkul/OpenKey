package com.example.speech

import com.example.data.model.SpeechEngineType
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.repository.HandyKeyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

class SpeechEngineRouter(
    val aiCoreSpeechEngine: AiCoreSpeechEngine,
    val localSherpaOnnxSpeechEngine: LocalSherpaOnnxSpeechEngine,
    val localVoskSpeechEngine: LocalVoskSpeechEngine,
    val androidFallbackEngine: AndroidOnDeviceSpeechEngine,
    private val repository: HandyKeyRepository
) {
    private var currentActiveEngineType: SpeechEngineType? = null

    fun startListening(
        modelSpec: SpeechModelSpec,
        speechLanguageCode: String = SpeechLanguageCatalog.AUTO
    ): Flow<TranscriptionEvent> = flow {
        when (modelSpec.engineType) {
            SpeechEngineType.AICORE_ADVANCED,
            SpeechEngineType.AICORE_BASIC -> {
                val advanced = modelSpec.engineType == SpeechEngineType.AICORE_ADVANCED
                val status = aiCoreSpeechEngine.checkStatus(advanced, modelSpec.toLocale())
                if (status != AiCoreCapabilityStatus.UNAVAILABLE) {
                    currentActiveEngineType = modelSpec.engineType
                    emitAll(aiCoreSpeechEngine.startListening(advanced, modelSpec.toLocale()))
                } else {
                    val downloaded = repository.downloadedModels.first().values
                        .sortedByDescending { it.downloadedAt }
                        .firstOrNull()
                    val verifiedFallbackPath = downloaded?.let {
                        repository.getVerifiedLocalModelPath(it.modelId)
                    }
                    if (downloaded != null && verifiedFallbackPath != null) {
                        val fallbackSpec = repository.resolveModelSpec(downloaded.modelId)
                        emit(
                            TranscriptionEvent.InfoNotice(
                                "AI Core unavailable on this phone · Using ${fallbackSpec.displayName}"
                            )
                        )
                        if (fallbackSpec.engineType == SpeechEngineType.SHERPA_ONNX) {
                            currentActiveEngineType = SpeechEngineType.SHERPA_ONNX
                            emitAll(
                                localSherpaOnnxSpeechEngine.startListening(
                                    verifiedFallbackPath,
                                    fallbackSpec,
                                    speechLanguageCode
                                )
                            )
                        } else {
                            currentActiveEngineType = SpeechEngineType.LOCAL_VOSK
                            emitAll(
                                localVoskSpeechEngine.startListening(
                                    verifiedFallbackPath,
                                    fallbackSpec.shortBadge
                                )
                            )
                        }
                    } else {
                        emit(
                            TranscriptionEvent.InfoNotice(
                                "AI Core unavailable on this device · Using Android on-device fallback"
                            )
                        )
                        currentActiveEngineType = SpeechEngineType.ANDROID_ON_DEVICE
                        emitAll(androidFallbackEngine.startListening(modelSpec.toLocale(speechLanguageCode)))
                    }
                }
            }

            SpeechEngineType.SHERPA_ONNX -> {
                val verifiedPath = repository.getVerifiedLocalModelPath(modelSpec.id)
                if (verifiedPath != null) {
                    currentActiveEngineType = SpeechEngineType.SHERPA_ONNX
                    emitAll(
                        localSherpaOnnxSpeechEngine.startListening(
                            verifiedPath,
                            modelSpec,
                            speechLanguageCode
                        )
                    )
                } else {
                    emit(
                        TranscriptionEvent.Error(
                            "${modelSpec.displayName} is not downloaded yet. Open HandyKey → Models to download it."
                        )
                    )
                }
            }

            SpeechEngineType.LOCAL_VOSK -> {
                val verifiedPath = repository.getVerifiedLocalModelPath(modelSpec.id)
                if (verifiedPath != null) {
                    currentActiveEngineType = SpeechEngineType.LOCAL_VOSK
                    emitAll(localVoskSpeechEngine.startListening(verifiedPath, modelSpec.displayName))
                } else {
                    emit(
                        TranscriptionEvent.Error(
                            "${modelSpec.displayName} is not downloaded yet. Open HandyKey → Models to download it."
                        )
                    )
                }
            }

            SpeechEngineType.ANDROID_ON_DEVICE -> {
                currentActiveEngineType = SpeechEngineType.ANDROID_ON_DEVICE
                emitAll(androidFallbackEngine.startListening(modelSpec.toLocale(speechLanguageCode)))
            }
        }
    }

    fun transcribeSavedAudio(
        modelSpec: SpeechModelSpec,
        pcm16k: ShortArray,
        sourceLabel: String,
        speechLanguageCode: String = SpeechLanguageCatalog.AUTO
    ): Flow<TranscriptionEvent> = flow {
        when (modelSpec.engineType) {
            SpeechEngineType.SHERPA_ONNX -> {
                val verifiedPath = repository.getVerifiedLocalModelPath(modelSpec.id)
                if (verifiedPath != null) {
                    emitAll(
                        localSherpaOnnxSpeechEngine.transcribePcm(
                            verifiedPath,
                            modelSpec,
                            pcm16k,
                            sourceLabel,
                            speechLanguageCode
                        )
                    )
                } else {
                    emit(
                        TranscriptionEvent.Error(
                            "${modelSpec.displayName} is not downloaded yet. Open Models to download it."
                        )
                    )
                }
            }

            SpeechEngineType.LOCAL_VOSK -> {
                val verifiedPath = repository.getVerifiedLocalModelPath(modelSpec.id)
                if (verifiedPath != null) {
                    emitAll(localVoskSpeechEngine.transcribePcm(verifiedPath, modelSpec.displayName, pcm16k, sourceLabel))
                } else {
                    emit(
                        TranscriptionEvent.Error(
                            "${modelSpec.displayName} is not downloaded yet. Open Models to download it."
                        )
                    )
                }
            }

            SpeechEngineType.AICORE_ADVANCED,
            SpeechEngineType.AICORE_BASIC,
            SpeechEngineType.ANDROID_ON_DEVICE -> {
                val downloaded = repository.downloadedModels.first().values
                    .sortedByDescending { it.downloadedAt }
                    .firstOrNull()
                val verifiedFallbackPath = downloaded?.let { repository.getVerifiedLocalModelPath(it.modelId) }
                if (downloaded != null && verifiedFallbackPath != null) {
                    val fallbackSpec = repository.resolveModelSpec(downloaded.modelId)
                    emit(
                        TranscriptionEvent.InfoNotice(
                            "${modelSpec.shortBadge} requires live mic · Testing sample with ${fallbackSpec.displayName}"
                        )
                    )
                    if (fallbackSpec.engineType == SpeechEngineType.SHERPA_ONNX) {
                        emitAll(
                            localSherpaOnnxSpeechEngine.transcribePcm(
                                verifiedFallbackPath,
                                fallbackSpec,
                                pcm16k,
                                sourceLabel,
                                speechLanguageCode
                            )
                        )
                    } else {
                        emitAll(
                            localVoskSpeechEngine.transcribePcm(
                                verifiedFallbackPath,
                                fallbackSpec.displayName,
                                pcm16k,
                                sourceLabel
                            )
                        )
                    }
                } else {
                    emit(
                        TranscriptionEvent.Error(
                            "Download any offline model (e.g. Moonshine, Whisper, Parakeet, Cohere, or Vosk) in Models to test saved speech audio."
                        )
                    )
                }
            }
        }
    }

    suspend fun stopListening() {
        when (currentActiveEngineType) {
            SpeechEngineType.AICORE_ADVANCED,
            SpeechEngineType.AICORE_BASIC -> aiCoreSpeechEngine.stop()
            SpeechEngineType.SHERPA_ONNX -> localSherpaOnnxSpeechEngine.requestStop()
            SpeechEngineType.LOCAL_VOSK -> localVoskSpeechEngine.requestStop()
            SpeechEngineType.ANDROID_ON_DEVICE -> androidFallbackEngine.stop()
            null -> {
                localSherpaOnnxSpeechEngine.requestStop()
                localVoskSpeechEngine.requestStop()
                aiCoreSpeechEngine.stop()
                androidFallbackEngine.stop()
            }
        }
    }
}
