package com.example.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.TextPolishTransform
import com.example.data.preferences.KeyboardPreferences
import com.example.data.repository.HandyKeyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DictationStatus {
    IDLE,
    PREPARING,
    LISTENING,
    PROCESSING,
    POLISHING,
    ERROR
}

data class DictationUiState(
    val status: DictationStatus = DictationStatus.IDLE,
    val isHandsFreeLocked: Boolean = false,
    val partialText: String = "",
    val activeEngineLabel: String = "",
    val amplitudeLevel: Float = 0f,
    val elapsedMs: Long = 0L,
    val infoNotice: String? = null,
    val errorMessage: String? = null,
    val lastRawText: String? = null,
    val lastCommittedText: String? = null,
    val lastCommittedLength: Int = 0,
    val lastCommittedEntryId: Long? = null,
    val lastAppliedTransform: TextPolishTransform = TextPolishTransform.NONE
) {
    val isRecording: Boolean
        get() = status == DictationStatus.PREPARING || status == DictationStatus.LISTENING
}

interface TextCommitTarget {
    fun onComposingPartial(text: String)
    fun onCommitText(text: String)
    fun onReplacePreviousSpan(previousLength: Int, newText: String)
    fun onDeletePreviousSpan(length: Int)
}

class DictationSessionController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: HandyKeyRepository,
    private val router: SpeechEngineRouter,
    private val polishPipeline: LocalTranscriptPolishPipeline,
    private val aiCorePolishService: AiCoreTextPolishService,
    private val target: TextCommitTarget
) {
    private val _uiState = MutableStateFlow(DictationUiState())
    val uiState: StateFlow<DictationUiState> = _uiState.asStateFlow()

    private var listeningJob: Job? = null
    private var timerJob: Job? = null
    private var sessionStartTimeMs: Long = 0L

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun startRecording(locked: Boolean = false) {
        if (!hasMicPermission()) {
            _uiState.update {
                it.copy(
                    status = DictationStatus.ERROR,
                    errorMessage = "Microphone permission required. Allow Mic in OpenKey Studio."
                )
            }
            return
        }
        if (_uiState.value.isRecording) return

        listeningJob?.cancel()
        timerJob?.cancel()
        sessionStartTimeMs = System.currentTimeMillis()

        _uiState.update {
            it.copy(
                status = DictationStatus.PREPARING,
                isHandsFreeLocked = locked,
                partialText = "",
                amplitudeLevel = 0.08f,
                elapsedMs = 0L,
                infoNotice = null,
                errorMessage = null
            )
        }

        timerJob = scope.launch {
            while (true) {
                delay(200L)
                _uiState.update {
                    it.copy(elapsedMs = System.currentTimeMillis() - sessionStartTimeMs)
                }
            }
        }

        listeningJob = scope.launch {
            val prefs: KeyboardPreferences = repository.preferencesFlow.first()
            val modelSpec = repository.resolveModelSpec(prefs.activeModelId)
            var latestPartial = ""
            var finalReceived = false

            router.startListening(modelSpec, prefs.speechLanguageCode).collect { event ->
                when (event) {
                    is TranscriptionEvent.Preparing -> {
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.PREPARING,
                                activeEngineLabel = modelSpec.shortBadge
                            )
                        }
                    }

                    is TranscriptionEvent.Listening -> {
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.LISTENING,
                                activeEngineLabel = event.engineBadge
                            )
                        }
                    }

                    is TranscriptionEvent.Amplitude -> {
                        _uiState.update { it.copy(amplitudeLevel = event.level) }
                    }

                    is TranscriptionEvent.Partial -> {
                        latestPartial = event.text
                        _uiState.update { it.copy(partialText = event.text) }
                        if (prefs.livePartialComposing) {
                            target.onComposingPartial(event.text)
                        }
                    }

                    is TranscriptionEvent.InfoNotice -> {
                        _uiState.update { it.copy(infoNotice = event.message) }
                    }

                    is TranscriptionEvent.Final -> {
                        finalReceived = true
                        finalizeAndCommit(
                            rawText = event.text,
                            engineUsed = event.engineUsed,
                            modelId = modelSpec.id,
                            prefs = prefs
                        )
                    }

                    is TranscriptionEvent.Error -> {
                        timerJob?.cancel()
                        if (prefs.livePartialComposing && latestPartial.isNotBlank()) {
                            target.onComposingPartial("")
                        }
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.ERROR,
                                isHandsFreeLocked = false,
                                amplitudeLevel = 0f,
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }

            if (!finalReceived && _uiState.value.status != DictationStatus.ERROR) {
                if (latestPartial.isNotBlank()) {
                    finalizeAndCommit(
                        rawText = latestPartial,
                        engineUsed = modelSpec.displayName,
                        modelId = modelSpec.id,
                        prefs = prefs
                    )
                } else {
                    timerJob?.cancel()
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.IDLE,
                            isHandsFreeLocked = false,
                            amplitudeLevel = 0f
                        )
                    }
                }
            }
        }
    }

    fun stopRecording() {
        if (!_uiState.value.isRecording) return
        _uiState.update {
            it.copy(
                status = DictationStatus.PROCESSING,
                isHandsFreeLocked = false,
                amplitudeLevel = 0f
            )
        }
        scope.launch {
            router.stopListening()
        }
    }

    /**
     * Runs real 16 kHz mono PCM speech audio through the active local speech engine
     * and the complete polish/history/commit pipeline (without requiring a live microphone).
     */
    fun transcribePcmAudio(pcm16k: ShortArray, sourceLabel: String) {
        listeningJob?.cancel()
        timerJob?.cancel()
        sessionStartTimeMs = System.currentTimeMillis()

        _uiState.update {
            it.copy(
                status = DictationStatus.PROCESSING,
                isHandsFreeLocked = false,
                partialText = "",
                amplitudeLevel = 0f,
                elapsedMs = 0L,
                infoNotice = "Preparing $sourceLabel…",
                errorMessage = null
            )
        }

        listeningJob = scope.launch {
            val prefs: KeyboardPreferences = repository.preferencesFlow.first()
            val modelSpec = repository.resolveModelSpec(prefs.activeModelId)
            var latestPartial = ""
            var finalReceived = false

            router.transcribeSavedAudio(modelSpec, pcm16k, sourceLabel, prefs.speechLanguageCode).collect { event ->
                when (event) {
                    is TranscriptionEvent.Preparing -> {
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.PROCESSING,
                                activeEngineLabel = modelSpec.shortBadge
                            )
                        }
                    }

                    is TranscriptionEvent.Partial -> {
                        latestPartial = event.text
                        _uiState.update { it.copy(partialText = event.text) }
                    }

                    is TranscriptionEvent.InfoNotice -> {
                        _uiState.update { it.copy(infoNotice = event.message) }
                    }

                    is TranscriptionEvent.Final -> {
                        finalReceived = true
                        finalizeAndCommit(
                            rawText = event.text,
                            engineUsed = event.engineUsed,
                            modelId = modelSpec.id,
                            prefs = prefs
                        )
                    }

                    is TranscriptionEvent.Error -> {
                        _uiState.update {
                            it.copy(
                                status = DictationStatus.ERROR,
                                amplitudeLevel = 0f,
                                errorMessage = event.message
                            )
                        }
                    }

                    else -> Unit
                }
            }

            if (!finalReceived && _uiState.value.status != DictationStatus.ERROR) {
                if (latestPartial.isNotBlank()) {
                    finalizeAndCommit(
                        rawText = latestPartial,
                        engineUsed = modelSpec.displayName,
                        modelId = modelSpec.id,
                        prefs = prefs
                    )
                } else {
                    _uiState.update { it.copy(status = DictationStatus.IDLE) }
                }
            }
        }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            stopRecording()
        } else {
            startRecording(locked = false)
        }
    }

    fun lockHandsFree() {
        if (_uiState.value.isRecording) {
            _uiState.update { it.copy(isHandsFreeLocked = true) }
        }
    }

    fun onHoldRelease() {
        if (_uiState.value.isRecording && !_uiState.value.isHandsFreeLocked) {
            stopRecording()
        }
    }

    fun undoLastDictation() {
        val len = _uiState.value.lastCommittedLength
        if (len <= 0) return
        target.onDeletePreviousSpan(len)
        _uiState.update {
            it.copy(
                lastRawText = null,
                lastCommittedText = null,
                lastCommittedLength = 0,
                lastCommittedEntryId = null,
                infoNotice = "Undid last dictation"
            )
        }
    }

    fun revertLastToRaw() {
        val state = _uiState.value
        val rawText = state.lastRawText?.takeIf { it.isNotBlank() } ?: return
        val previousLength = state.lastCommittedLength
        if (previousLength <= 0 || rawText == state.lastCommittedText) return
        val entryId = state.lastCommittedEntryId

        scope.launch {
            val prefs = repository.preferencesFlow.first()
            val payload = if (prefs.autoSpaceAfterCommit) "$rawText " else rawText
            target.onReplacePreviousSpan(previousLength, payload)
            if (entryId != null) {
                repository.updateTranscriptionText(entryId, rawText, TextPolishTransform.NONE)
            }
            _uiState.update {
                it.copy(
                    lastCommittedText = rawText,
                    lastCommittedLength = payload.length,
                    lastAppliedTransform = TextPolishTransform.NONE,
                    infoNotice = "Reverted to raw transcript"
                )
            }
        }
    }

    fun applyPolishTransform(transform: TextPolishTransform) {
        val sourceText = _uiState.value.lastCommittedText ?: return
        val previousLength = _uiState.value.lastCommittedLength
        val entryId = _uiState.value.lastCommittedEntryId

        scope.launch {
            val prefs = repository.preferencesFlow.first()
            val protectedTerms = repository.getEnabledDictionaryRules()
                .map { it.replacementText.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            _uiState.update {
                it.copy(
                    status = DictationStatus.POLISHING,
                    errorMessage = null,
                    infoNotice = "Running AI Core ${transform.label}…"
                )
            }
            val result = if (transform == TextPolishTransform.PROOFREAD) {
                aiCorePolishService.postProcessMinimal(
                    input = sourceText,
                    speechLanguageCode = prefs.speechLanguageCode,
                    strictness = prefs.postProcessingStrictness,
                    protectedTerms = protectedTerms
                )
            } else {
                aiCorePolishService.rewrite(sourceText, transform)
            }

            when (result) {
                is PolishResult.Success -> {
                    val committedPayload = if (prefs.autoSpaceAfterCommit) "${result.text} " else result.text
                    if (previousLength > 0 && result.text != sourceText) {
                        target.onReplacePreviousSpan(previousLength, committedPayload)
                    }
                    if (entryId != null && result.text != sourceText) {
                        repository.updateTranscriptionText(entryId, result.text, transform)
                    }
                    val notice = result.diffSummary?.let { "AI Core · $it" }
                        ?: "Applied AI Core ${transform.label}"
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.IDLE,
                            lastCommittedText = result.text,
                            lastCommittedLength = if (result.text != sourceText) committedPayload.length else previousLength,
                            lastAppliedTransform = if (result.text != sourceText) transform else it.lastAppliedTransform,
                            infoNotice = notice
                        )
                    }
                }

                is PolishResult.Unavailable -> {
                    _uiState.update {
                        it.copy(
                            status = DictationStatus.IDLE,
                            infoNotice = null,
                            errorMessage = result.reason
                        )
                    }
                }
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(errorMessage = null, infoNotice = null) }
    }

    fun clearLastCommitted() {
        _uiState.update {
            it.copy(
                lastRawText = null,
                lastCommittedText = null,
                lastCommittedLength = 0,
                lastCommittedEntryId = null
            )
        }
    }

    fun cancelAndReset() {
        listeningJob?.cancel()
        timerJob?.cancel()
        scope.launch { router.stopListening() }
        _uiState.update {
            it.copy(
                status = DictationStatus.IDLE,
                isHandsFreeLocked = false,
                partialText = "",
                amplitudeLevel = 0f
            )
        }
    }

    private suspend fun finalizeAndCommit(
        rawText: String,
        engineUsed: String,
        modelId: String,
        prefs: KeyboardPreferences
    ) {
        timerJob?.cancel()
        val elapsed = (System.currentTimeMillis() - sessionStartTimeMs).coerceAtLeast(1000L)
        _uiState.update {
            it.copy(
                status = if (prefs.autoProofreadWithAiCore) DictationStatus.POLISHING else DictationStatus.PROCESSING,
                amplitudeLevel = 0f
            )
        }

        val polished = polishPipeline.process(rawText, prefs)
        val finalClean = polished.finalText
        if (finalClean.isBlank()) {
            _uiState.update {
                it.copy(
                    status = DictationStatus.IDLE,
                    partialText = "",
                    isHandsFreeLocked = false
                )
            }
            return
        }

        val payload = if (prefs.autoSpaceAfterCommit) "$finalClean " else finalClean
        target.onCommitText(payload)

        val entryId = repository.recordTranscription(
            rawText = polished.rawText,
            finalText = finalClean,
            transform = polished.transform,
            modelId = modelId,
            modelDisplayName = engineUsed,
            durationMs = elapsed
        )

        _uiState.update {
            it.copy(
                status = DictationStatus.IDLE,
                isHandsFreeLocked = false,
                partialText = "",
                amplitudeLevel = 0f,
                lastRawText = polished.rawText,
                lastCommittedText = finalClean,
                lastCommittedLength = payload.length,
                lastCommittedEntryId = entryId,
                lastAppliedTransform = polished.transform,
                infoNotice = polished.postProcessNotice
            )
        }
    }
}
