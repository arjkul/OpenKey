package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HandyKeyApplication
import com.example.data.local.DictionaryRuleEntity
import com.example.data.local.DownloadedModelEntity
import com.example.data.local.TranscriptionEntryEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.DefaultKeyboardView
import com.example.data.model.DictationTriggerMode
import com.example.data.model.DictionaryRuleType
import com.example.data.model.KeyboardPanelMode
import com.example.data.model.PostProcessingStrictness
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.model.TextPolishTransform
import com.example.data.preferences.KeyboardPreferences
import com.example.data.repository.DictationStats
import com.example.ime.InputFieldSignals
import com.example.ime.KeyboardContextDecisionModel
import com.example.ime.NumericKeypadVariant
import com.example.speech.AiCoreCapabilityStatus
import com.example.speech.AiCoreDownloadProgress
import com.example.speech.DictationSessionController
import com.example.speech.DictationUiState
import com.example.speech.HuggingFaceImportResult
import com.example.speech.LocalDownloadState
import com.example.speech.PolishResult
import com.example.speech.TextCommitTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SystemReadinessState(
    val hasMicPermission: Boolean = false,
    val isKeyboardEnabled: Boolean = false,
    val isKeyboardSelected: Boolean = false
)

data class AiCoreCapabilitiesUiState(
    val speechAdvanced: AiCoreCapabilityStatus = AiCoreCapabilityStatus.CHECKING,
    val speechBasic: AiCoreCapabilityStatus = AiCoreCapabilityStatus.CHECKING,
    val proofreader: AiCoreCapabilityStatus = AiCoreCapabilityStatus.CHECKING,
    val rewriter: AiCoreCapabilityStatus = AiCoreCapabilityStatus.CHECKING,
    val downloadingKeys: Set<String> = emptySet(),
    val statusMessage: String? = null
)

data class HuggingFaceImportUiState(
    val isResolving: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val pendingSpec: SpeechModelSpec? = null
)

enum class StudioFieldPreset(
    val label: String,
    val placeholder: String,
    val enterActionLabel: String?,
    val signals: InputFieldSignals
) {
    MESSAGE_REPLY(
        label = "Message",
        placeholder = "Reply to a message — smart decision model opens the Voice Mic deck…",
        enterActionLabel = "Send",
        signals = InputFieldSignals(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            imeOptions = EditorInfo.IME_ACTION_SEND,
            packageName = "com.google.android.apps.messaging",
            hintText = "Text message"
        )
    ),
    ADDRESS_BAR(
        label = "Address Bar",
        placeholder = "Search or type web address (https://…) — defaults to QWERTY…",
        enterActionLabel = "Go",
        signals = InputFieldSignals(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            imeOptions = EditorInfo.IME_ACTION_GO,
            packageName = "com.android.chrome",
            hintText = "Search or type web address"
        )
    ),
    CALCULATOR(
        label = "Calculator",
        placeholder = "Enter math expression or numbers — defaults to Numeric Keypad…",
        enterActionLabel = null,
        signals = InputFieldSignals(
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED,
            imeOptions = EditorInfo.IME_ACTION_DONE,
            packageName = "com.google.android.calculator",
            hintText = "Calculate"
        )
    ),
    SEARCH_BAR(
        label = "Search",
        placeholder = "Search apps, contacts, or web — defaults to QWERTY…",
        enterActionLabel = "Search",
        signals = InputFieldSignals(
            inputType = InputType.TYPE_CLASS_TEXT,
            imeOptions = EditorInfo.IME_ACTION_SEARCH,
            packageName = "com.android.vending",
            hintText = "Search"
        )
    )
}

class HandyKeyViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as HandyKeyApplication).container
    private val repository = container.repository

    val preferences: StateFlow<KeyboardPreferences> = repository.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = KeyboardPreferences()
    )

    val transcriptions: StateFlow<List<TranscriptionEntryEntity>> = repository.allTranscriptions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val recentTranscriptions: StateFlow<List<TranscriptionEntryEntity>> = repository.recentTranscriptions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val downloadedModels: StateFlow<Map<String, DownloadedModelEntity>> = repository.downloadedModels.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap()
    )

    val customImportedModels: StateFlow<List<SpeechModelSpec>> = repository.customImportedModels.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val localDownloadStates: StateFlow<Map<String, LocalDownloadState>> =
        container.modelDownloadManager.downloadStates

    val dictionaryRules: StateFlow<List<DictionaryRuleEntity>> = repository.dictionaryRules.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val dictationStats: StateFlow<DictationStats> = repository.dictationStats.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DictationStats()
    )

    private val _readiness = MutableStateFlow(SystemReadinessState())
    val readiness: StateFlow<SystemReadinessState> = _readiness.asStateFlow()

    private val _aiCoreState = MutableStateFlow(AiCoreCapabilitiesUiState())
    val aiCoreState: StateFlow<AiCoreCapabilitiesUiState> = _aiCoreState.asStateFlow()

    private val _scratchpadText = MutableStateFlow("")
    val scratchpadText: StateFlow<String> = _scratchpadText.asStateFlow()

    private val _scratchpadPanelMode = MutableStateFlow(KeyboardPanelMode.VOICE)
    val scratchpadPanelMode: StateFlow<KeyboardPanelMode> = _scratchpadPanelMode.asStateFlow()

    private val _scratchpadFieldPreset = MutableStateFlow(StudioFieldPreset.MESSAGE_REPLY)
    val scratchpadFieldPreset: StateFlow<StudioFieldPreset> = _scratchpadFieldPreset.asStateFlow()

    private val _scratchpadNumericVariant = MutableStateFlow(NumericKeypadVariant.STANDARD)
    val scratchpadNumericVariant: StateFlow<NumericKeypadVariant> = _scratchpadNumericVariant.asStateFlow()

    private val _scratchpadContextBadge = MutableStateFlow<String?>(StudioFieldPreset.MESSAGE_REPLY.label)
    val scratchpadContextBadge: StateFlow<String?> = _scratchpadContextBadge.asStateFlow()

    private val _vaultStatusBanner = MutableStateFlow<String?>(null)
    val vaultStatusBanner: StateFlow<String?> = _vaultStatusBanner.asStateFlow()

    private val _hfImportState = MutableStateFlow(HuggingFaceImportUiState())
    val hfImportState: StateFlow<HuggingFaceImportUiState> = _hfImportState.asStateFlow()

    private val _isLoadingSampleAudio = MutableStateFlow(false)
    val isLoadingSampleAudio: StateFlow<Boolean> = _isLoadingSampleAudio.asStateFlow()

    private val _sampleAudioError = MutableStateFlow<String?>(null)
    val sampleAudioError: StateFlow<String?> = _sampleAudioError.asStateFlow()

    private var composingLength = 0

    val scratchpadDictationController: DictationSessionController = DictationSessionController(
        context = application.applicationContext,
        scope = viewModelScope,
        repository = repository,
        router = container.speechEngineRouter,
        polishPipeline = container.polishPipeline,
        aiCorePolishService = container.aiCoreTextPolishService,
        target = object : TextCommitTarget {
            override fun onComposingPartial(text: String) {
                _scratchpadText.update { current ->
                    val base = if (composingLength > 0 && current.length >= composingLength) {
                        current.dropLast(composingLength)
                    } else {
                        current
                    }
                    composingLength = text.length
                    base + text
                }
            }

            override fun onCommitText(text: String) {
                _scratchpadText.update { current ->
                    val base = if (composingLength > 0 && current.length >= composingLength) {
                        current.dropLast(composingLength)
                    } else {
                        current
                    }
                    composingLength = 0
                    base + text
                }
            }

            override fun onReplacePreviousSpan(previousLength: Int, newText: String) {
                composingLength = 0
                _scratchpadText.update { current ->
                    val trimmed = if (current.length >= previousLength) {
                        current.dropLast(previousLength)
                    } else {
                        ""
                    }
                    trimmed + newText
                }
            }

            override fun onDeletePreviousSpan(length: Int) {
                composingLength = 0
                _scratchpadText.update { current ->
                    if (current.length >= length) current.dropLast(length) else ""
                }
            }
        }
    )

    val scratchpadDictationState: StateFlow<DictationUiState> = scratchpadDictationController.uiState

    init {
        refreshSystemReadiness()
        refreshAiCoreCapabilities()
        viewModelScope.launch {
            repository.auditDownloadedModels()
        }
    }

    fun refreshSystemReadiness() {
        val ctx = getApplication<Application>().applicationContext
        val hasMic = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val enabledList = runCatching { imm?.enabledInputMethodList.orEmpty() }.getOrDefault(emptyList())
        val isEnabled = enabledList.any { it.packageName == ctx.packageName }

        val defaultIme = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        val isSelected = defaultIme.startsWith(ctx.packageName)

        _readiness.value = SystemReadinessState(
            hasMicPermission = hasMic,
            isKeyboardEnabled = isEnabled,
            isKeyboardSelected = isSelected
        )
    }

    fun refreshAiCoreCapabilities() {
        viewModelScope.launch {
            _aiCoreState.update {
                it.copy(
                    speechAdvanced = AiCoreCapabilityStatus.CHECKING,
                    speechBasic = AiCoreCapabilityStatus.CHECKING,
                    proofreader = AiCoreCapabilityStatus.CHECKING,
                    rewriter = AiCoreCapabilityStatus.CHECKING
                )
            }
            val adv = container.aiCoreSpeechEngine.checkStatus(advanced = true)
            val basic = container.aiCoreSpeechEngine.checkStatus(advanced = false)
            val proof = container.aiCoreTextPolishService.checkProofreaderStatus()
            val rewrite = container.aiCoreTextPolishService.checkRewriterStatus()

            _aiCoreState.update {
                it.copy(
                    speechAdvanced = adv,
                    speechBasic = basic,
                    proofreader = proof,
                    rewriter = rewrite
                )
            }
        }
    }

    fun downloadAiCoreSpeech(advanced: Boolean) {
        val key = if (advanced) "speech_adv" else "speech_basic"
        if (key in _aiCoreState.value.downloadingKeys) return

        viewModelScope.launch {
            _aiCoreState.update {
                it.copy(
                    downloadingKeys = it.downloadingKeys + key,
                    statusMessage = "Requesting AI Core speech model download…"
                )
            }
            container.aiCoreSpeechEngine.downloadModel(advanced = advanced).collect { progress ->
                when (progress) {
                    is AiCoreDownloadProgress.Started -> {
                        _aiCoreState.update { it.copy(statusMessage = "Downloading AI Core speech model…") }
                    }
                    is AiCoreDownloadProgress.Progress -> {
                        val mb = progress.bytesDownloaded / (1024f * 1024f)
                        _aiCoreState.update {
                            it.copy(statusMessage = "AI Core speech downloading (%.1f MB)…".format(mb))
                        }
                    }
                    is AiCoreDownloadProgress.Completed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = "AI Core speech model is ready on this device."
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                    is AiCoreDownloadProgress.Failed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = progress.message
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                }
            }
        }
    }

    fun downloadAiCoreProofreader() {
        val key = "proofreader"
        if (key in _aiCoreState.value.downloadingKeys) return

        viewModelScope.launch {
            _aiCoreState.update {
                it.copy(
                    downloadingKeys = it.downloadingKeys + key,
                    statusMessage = "Downloading AI Core Proofreader…"
                )
            }
            container.aiCoreTextPolishService.downloadProofreader().collect { progress ->
                when (progress) {
                    is AiCoreDownloadProgress.Started -> Unit
                    is AiCoreDownloadProgress.Progress -> {
                        val mb = progress.bytesDownloaded / (1024f * 1024f)
                        _aiCoreState.update {
                            it.copy(statusMessage = "AI Core Proofreader downloading (%.1f MB)…".format(mb))
                        }
                    }
                    is AiCoreDownloadProgress.Completed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = "AI Core Proofreader ready."
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                    is AiCoreDownloadProgress.Failed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = progress.message
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                }
            }
        }
    }

    fun downloadAiCoreRewriter() {
        val key = "rewriter"
        if (key in _aiCoreState.value.downloadingKeys) return

        viewModelScope.launch {
            _aiCoreState.update {
                it.copy(
                    downloadingKeys = it.downloadingKeys + key,
                    statusMessage = "Downloading AI Core Tone Rewriter…"
                )
            }
            container.aiCoreTextPolishService.downloadRewriter().collect { progress ->
                when (progress) {
                    is AiCoreDownloadProgress.Started -> Unit
                    is AiCoreDownloadProgress.Progress -> {
                        val mb = progress.bytesDownloaded / (1024f * 1024f)
                        _aiCoreState.update {
                            it.copy(statusMessage = "AI Core Rewriter downloading (%.1f MB)…".format(mb))
                        }
                    }
                    is AiCoreDownloadProgress.Completed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = "AI Core Tone Rewriter ready."
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                    is AiCoreDownloadProgress.Failed -> {
                        _aiCoreState.update {
                            it.copy(
                                downloadingKeys = it.downloadingKeys - key,
                                statusMessage = progress.message
                            )
                        }
                        refreshAiCoreCapabilities()
                    }
                }
            }
        }
    }

    fun startLocalModelDownload(spec: SpeechModelSpec) {
        container.modelDownloadManager.startDownload(spec, autoActivateOnComplete = true)
    }

    fun importCustomHuggingFaceRepo(
        rawRepoInput: String,
        languageCode: String = SpeechLanguageCatalog.AUTO
    ) {
        if (_hfImportState.value.isResolving) return
        viewModelScope.launch {
            _hfImportState.value = HuggingFaceImportUiState(
                isResolving = true,
                statusMessage = "Inspecting Hugging Face repository…"
            )
            when (val result = container.modelDownloadManager.resolveCustomHuggingFaceRepo(rawRepoInput, languageCode)) {
                is HuggingFaceImportResult.Success -> {
                    _hfImportState.value = HuggingFaceImportUiState(
                        isResolving = false,
                        statusMessage = "Downloading ${result.spec.displayName} (${result.spec.downloadFiles.size} files)…",
                        pendingSpec = result.spec
                    )
                    container.modelDownloadManager.startDownload(result.spec, autoActivateOnComplete = true)
                }
                is HuggingFaceImportResult.Error -> {
                    _hfImportState.value = HuggingFaceImportUiState(
                        isResolving = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun dismissHfImportStatus() {
        _hfImportState.value = HuggingFaceImportUiState()
    }

    fun cancelLocalModelDownload(modelId: String) {
        container.modelDownloadManager.cancelDownload(modelId)
    }

    fun deleteLocalModel(modelId: String) {
        viewModelScope.launch {
            container.modelDownloadManager.deleteModel(modelId)
            if (preferences.value.activeModelId == modelId) {
                repository.preferences.setActiveModelId(SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN)
            }
        }
    }

    fun selectActiveModel(modelId: String) {
        viewModelScope.launch {
            repository.preferences.setActiveModelId(modelId)
        }
    }

    fun setSpeechLanguageCode(code: String) {
        viewModelScope.launch {
            repository.preferences.setSpeechLanguageCode(code)
        }
    }

    fun cycleReadyModel() {
        viewModelScope.launch {
            val downloaded = repository.downloadedModels.first()
            val readyIds = buildList {
                add(SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN)
                add(SpeechModelCatalog.MODEL_AICORE_BASIC_EN)
                downloaded.keys.forEach { add(it) }
                add(SpeechModelCatalog.MODEL_ANDROID_FALLBACK_EN)
            }.distinct()
            val currentIdx = readyIds.indexOf(preferences.value.activeModelId)
            val nextId = readyIds[(currentIdx + 1) % readyIds.size]
            repository.preferences.setActiveModelId(nextId)
        }
    }

    // Scratchpad controls
    fun setScratchpadText(text: String) {
        composingLength = 0
        _scratchpadText.value = text
    }

    fun clearScratchpad() {
        composingLength = 0
        _scratchpadText.value = ""
        scratchpadDictationController.clearLastCommitted()
    }

    fun setScratchpadPanelMode(mode: KeyboardPanelMode) {
        _scratchpadPanelMode.value = mode
    }

    fun selectStudioFieldPreset(preset: StudioFieldPreset) {
        _scratchpadFieldPreset.value = preset
        val decision = KeyboardContextDecisionModel.resolve(
            signals = preset.signals,
            defaultPreference = preferences.value.defaultKeyboardView
        )
        _scratchpadPanelMode.value = decision.panelMode
        _scratchpadNumericVariant.value = decision.numericVariant
        _scratchpadContextBadge.value = decision.category.badgeLabel
    }

    fun appendScratchpadChar(ch: String) {
        composingLength = 0
        scratchpadDictationController.clearLastCommitted()
        _scratchpadText.update { it + ch }
    }

    fun commitSwipedWordToScratchpad(word: String) {
        composingLength = 0
        scratchpadDictationController.clearLastCommitted()
        _scratchpadText.update { current ->
            val lastChar = current.lastOrNull()
            val needsLeadingSpace = lastChar != null && !lastChar.isWhitespace() && lastChar != '(' && lastChar != '"' && lastChar != '\''
            if (needsLeadingSpace) "$current $word" else current + word
        }
    }

    fun replaceLastScratchpadWord(previousLength: Int, replacement: String) {
        if (previousLength <= 0) return
        composingLength = 0
        _scratchpadText.update { current ->
            if (current.length >= previousLength) {
                current.dropLast(previousLength) + replacement
            } else {
                replacement
            }
        }
    }

    fun backspaceScratchpad() {
        composingLength = 0
        _scratchpadText.update { if (it.isNotEmpty()) it.dropLast(1) else it }
    }

    fun pasteHistoryToScratchpad(entry: TranscriptionEntryEntity) {
        val suffix = if (preferences.value.autoSpaceAfterCommit) " " else ""
        _scratchpadText.update { it + entry.finalText + suffix }
        _scratchpadPanelMode.value = KeyboardPanelMode.VOICE
    }

    fun testWithSampleHumanSpeech() {
        if (_isLoadingSampleAudio.value) return
        viewModelScope.launch {
            _isLoadingSampleAudio.value = true
            _sampleAudioError.value = null
            try {
                val (audio, label) = container.sampleSpeechAudioProvider.loadRealHumanSample()
                scratchpadDictationController.transcribePcmAudio(audio.pcm16kMono, label)
            } catch (t: Throwable) {
                _sampleAudioError.value = t.message ?: "Failed loading sample speech audio."
            } finally {
                _isLoadingSampleAudio.value = false
            }
        }
    }

    fun testWithTtsSpeech() {
        if (_isLoadingSampleAudio.value) return
        viewModelScope.launch {
            _isLoadingSampleAudio.value = true
            _sampleAudioError.value = null
            try {
                val audio = container.sampleSpeechAudioProvider.synthesizeWithAndroidTts()
                scratchpadDictationController.transcribePcmAudio(audio.pcm16kMono, "On-Device TTS Speech")
            } catch (t: Throwable) {
                _sampleAudioError.value = t.message ?: "On-device TTS synthesis unavailable on this device."
            } finally {
                _isLoadingSampleAudio.value = false
            }
        }
    }

    fun testWithPickedWavUri(uri: Uri) {
        if (_isLoadingSampleAudio.value) return
        viewModelScope.launch {
            _isLoadingSampleAudio.value = true
            _sampleAudioError.value = null
            try {
                val audio = container.sampleSpeechAudioProvider.loadFromUri(uri)
                scratchpadDictationController.transcribePcmAudio(audio.pcm16kMono, "Saved WAV File")
            } catch (t: Throwable) {
                _sampleAudioError.value = t.message ?: "Could not decode selected audio file as PCM WAV."
            } finally {
                _isLoadingSampleAudio.value = false
            }
        }
    }

    fun dismissSampleAudioError() {
        _sampleAudioError.value = null
    }

    // History & Dictionary mutations
    fun togglePinTranscription(entry: TranscriptionEntryEntity) {
        viewModelScope.launch {
            repository.setTranscriptionPinned(entry.id, !entry.isPinned)
        }
    }

    fun deleteTranscription(id: Long) {
        viewModelScope.launch {
            repository.deleteTranscription(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearAllTranscriptions()
        }
    }

    fun polishHistoryEntry(entry: TranscriptionEntryEntity, transform: TextPolishTransform) {
        viewModelScope.launch {
            _vaultStatusBanner.value = "Running AI Core ${transform.label}…"
            val prefs = preferences.value
            val protectedTerms = repository.getEnabledDictionaryRules()
                .map { it.replacementText.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            val result = if (transform == TextPolishTransform.PROOFREAD) {
                container.aiCoreTextPolishService.postProcessMinimal(
                    input = entry.finalText,
                    speechLanguageCode = prefs.speechLanguageCode,
                    strictness = prefs.postProcessingStrictness,
                    protectedTerms = protectedTerms
                )
            } else {
                container.aiCoreTextPolishService.rewrite(entry.finalText, transform)
            }
            when (result) {
                is PolishResult.Success -> {
                    if (result.text != entry.finalText) {
                        repository.updateTranscriptionText(entry.id, result.text, transform)
                    }
                    _vaultStatusBanner.value = result.diffSummary?.let { "AI Core · $it" }
                        ?: "Updated with AI Core ${transform.label}"
                }
                is PolishResult.Unavailable -> {
                    _vaultStatusBanner.value = result.reason
                }
            }
        }
    }

    fun revertHistoryEntryToRaw(entry: TranscriptionEntryEntity) {
        if (entry.rawText.isBlank() || entry.rawText == entry.finalText) return
        viewModelScope.launch {
            repository.updateTranscriptionText(entry.id, entry.rawText, TextPolishTransform.NONE)
            _vaultStatusBanner.value = "Restored original raw transcript"
        }
    }

    fun dismissVaultBanner() {
        _vaultStatusBanner.value = null
    }

    fun addDictionaryRule(trigger: String, replacement: String, type: DictionaryRuleType) {
        if (trigger.isBlank() || replacement.isBlank()) return
        viewModelScope.launch {
            repository.addDictionaryRule(trigger, replacement, type)
        }
    }

    fun toggleDictionaryRule(rule: DictionaryRuleEntity) {
        viewModelScope.launch {
            repository.setDictionaryRuleEnabled(rule.id, !rule.isEnabled)
        }
    }

    fun deleteDictionaryRule(id: Long) {
        viewModelScope.launch {
            repository.deleteDictionaryRule(id)
        }
    }

    // Settings toggles
    fun setTriggerMode(mode: DictationTriggerMode) {
        viewModelScope.launch { repository.preferences.setTriggerMode(mode) }
    }

    fun toggleTriggerMode() {
        val next = if (preferences.value.triggerMode == DictationTriggerMode.TAP_TO_TOGGLE) {
            DictationTriggerMode.HOLD_TO_TALK
        } else {
            DictationTriggerMode.TAP_TO_TOGGLE
        }
        setTriggerMode(next)
    }

    fun setDefaultKeyboardView(view: DefaultKeyboardView) {
        viewModelScope.launch { repository.preferences.setDefaultKeyboardView(view) }
        val decision = KeyboardContextDecisionModel.resolve(
            signals = _scratchpadFieldPreset.value.signals,
            defaultPreference = view
        )
        _scratchpadPanelMode.value = decision.panelMode
        _scratchpadNumericVariant.value = decision.numericVariant
        _scratchpadContextBadge.value = decision.category.badgeLabel
    }

    fun setFloatingMicWidgetEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setFloatingMicWidgetEnabled(enabled) }
    }

    fun setFloatingMicPosition(offsetXFraction: Float, offsetYDp: Float) {
        viewModelScope.launch {
            repository.preferences.setFloatingMicPosition(offsetXFraction, offsetYDp)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.preferences.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setDynamicColorEnabled(enabled) }
    }

    fun setRemoveFillerWords(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setRemoveFillerWords(enabled) }
    }

    fun setAutoProofread(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAutoProofreadWithAiCore(enabled) }
    }

    fun setPostProcessingStrictness(strictness: PostProcessingStrictness) {
        viewModelScope.launch { repository.preferences.setPostProcessingStrictness(strictness) }
    }

    fun setLivePartialComposing(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setLivePartialComposing(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setHapticFeedbackEnabled(enabled) }
    }

    fun setAutoSpace(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAutoSpaceAfterCommit(enabled) }
    }

    override fun onCleared() {
        scratchpadDictationController.cancelAndReset()
        super.onCleared()
    }
}
