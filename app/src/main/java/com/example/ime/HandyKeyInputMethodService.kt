package com.example.ime

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Region
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.HandyKeyApplication
import com.example.MainActivity
import com.example.data.model.DictationTriggerMode
import com.example.data.model.KeyboardPanelMode
import com.example.data.model.SpeechModelCatalog
import com.example.data.preferences.KeyboardPreferences
import com.example.speech.DictationSessionController
import com.example.speech.TextCommitTarget
import com.example.ui.theme.HandyKeyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HandyKeyInputMethodService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var releaseModelJob: Job? = null

    private lateinit var dictationController: DictationSessionController
    private var inputComposeView: ComposeView? = null
    private var floatingTouchableRects: List<Rect> = emptyList()

    private var currentPanelMode by mutableStateOf(KeyboardPanelMode.VOICE)
    private var currentNumericVariant by mutableStateOf(NumericKeypadVariant.STANDARD)
    private var currentContextBadge by mutableStateOf<String?>(null)
    private var enterActionLabel by mutableStateOf<String?>(null)
    private var currentEditorImeAction: Int = EditorInfo.IME_ACTION_NONE
    private var currentEditorImeOptions: Int = 0
    private var currentEditorInputType: Int = 0
    private var cachedPrefs: KeyboardPreferences = KeyboardPreferences()

    private val isFloatingVoiceActive: Boolean
        get() = cachedPrefs.floatingMicWidgetEnabled && currentPanelMode == KeyboardPanelMode.VOICE

    private val appContainer
        get() = (application as HandyKeyApplication).container

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        dictationController = DictationSessionController(
            context = this,
            scope = serviceScope,
            repository = appContainer.repository,
            router = appContainer.speechEngineRouter,
            polishPipeline = appContainer.polishPipeline,
            aiCorePolishService = appContainer.aiCoreTextPolishService,
            target = object : TextCommitTarget {
                override fun onComposingPartial(text: String) {
                    currentInputConnection?.setComposingText(text, 1)
                }

                override fun onCommitText(text: String) {
                    currentInputConnection?.commitText(text, 1)
                }

                override fun onReplacePreviousSpan(previousLength: Int, newText: String) {
                    currentInputConnection?.let { ic ->
                        ic.beginBatchEdit()
                        ic.deleteSurroundingText(previousLength, 0)
                        ic.commitText(newText, 1)
                        ic.endBatchEdit()
                    }
                }

                override fun onDeletePreviousSpan(length: Int) {
                    currentInputConnection?.deleteSurroundingText(length, 0)
                }
            }
        )

        serviceScope.launch {
            appContainer.repository.preferencesFlow.collect { prefs ->
                val wasFloating = isFloatingVoiceActive
                cachedPrefs = prefs
                if (wasFloating != isFloatingVoiceActive) {
                    requestInsetsRefresh()
                }
            }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onComputeInsets(outInsets: Insets) {
        if (!isFloatingVoiceActive) {
            super.onComputeInsets(outInsets)
            return
        }

        val decorView = window?.window?.decorView
        val decorHeight = decorView?.height ?: 0
        val decorWidth = decorView?.width ?: 0
        if (decorHeight <= 0 || decorWidth <= 0) {
            super.onComputeInsets(outInsets)
            return
        }

        // Keep the underlying app full-screen and unobstructed while floating
        outInsets.contentTopInsets = decorHeight
        outInsets.visibleTopInsets = decorHeight
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.setEmpty()

        val rects = floatingTouchableRects
        if (rects.isNotEmpty()) {
            val slopPx = (6f * resources.displayMetrics.density).toInt()
            rects.forEach { rect ->
                outInsets.touchableRegion.op(
                    (rect.left - slopPx).coerceAtLeast(0),
                    (rect.top - slopPx).coerceAtLeast(0),
                    (rect.right + slopPx).coerceAtMost(decorWidth),
                    (rect.bottom + slopPx).coerceAtMost(decorHeight),
                    Region.Op.UNION
                )
            }
        } else {
            // Safe initial touchable region on first frame before Compose layout reports exact bounds
            val halfW = (170f * resources.displayMetrics.density).toInt()
            val heightPx = (140f * resources.displayMetrics.density).toInt()
            outInsets.touchableRegion.set(
                (decorWidth / 2 - halfW).coerceAtLeast(0),
                (decorHeight - heightPx).coerceAtLeast(0),
                (decorWidth / 2 + halfW).coerceAtMost(decorWidth),
                decorHeight
            )
        }
    }

    private fun configureTransparentImeWindow() {
        window?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }

    private fun requestInsetsRefresh() {
        inputComposeView?.post {
            inputComposeView?.requestLayout()
            window?.window?.decorView?.requestLayout()
        }
    }

    override fun onCreateInputView(): View {
        configureTransparentImeWindow()

        val decorView = window?.window?.decorView
        decorView?.setViewTreeLifecycleOwner(this)
        decorView?.setViewTreeViewModelStoreOwner(this)
        decorView?.setViewTreeSavedStateRegistryOwner(this)

        return ComposeView(this).apply {
            inputComposeView = this
            setBackgroundColor(Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@HandyKeyInputMethodService)
            setViewTreeViewModelStoreOwner(this@HandyKeyInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@HandyKeyInputMethodService)

            setContent {
                val prefs by appContainer.repository.preferencesFlow.collectAsState(
                    initial = cachedPrefs
                )
                val dictationState by dictationController.uiState.collectAsState()
                val recentHistory by appContainer.repository.recentTranscriptions.collectAsState(
                    initial = emptyList()
                )
                val customModels by appContainer.repository.customImportedModels.collectAsState(
                    initial = emptyList()
                )
                val dictionaryRules by appContainer.repository.dictionaryRules.collectAsState(
                    initial = emptyList()
                )
                val customWords = dictionaryRules
                    .asSequence()
                    .filter { it.isEnabled }
                    .flatMap { listOf(it.spokenTrigger, it.replacementText) }
                    .flatMap { it.split(' ') }
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                    .distinct()
                    .toList()
                val activeModel = SpeechModelCatalog.findById(prefs.activeModelId, customModels)
                val showFloatingMic = prefs.floatingMicWidgetEnabled && currentPanelMode == KeyboardPanelMode.VOICE

                LaunchedEffect(showFloatingMic) {
                    if (!showFloatingMic) {
                        floatingTouchableRects = emptyList()
                    }
                    requestInsetsRefresh()
                }

                HandyKeyTheme(
                    themeMode = prefs.themeMode,
                    dynamicColor = prefs.dynamicColorEnabled
                ) {
                    if (showFloatingMic) {
                        FloatingMicOverlayStage(
                            dictationState = dictationState,
                            activeModel = activeModel,
                            speechLanguageCode = prefs.speechLanguageCode,
                            triggerMode = prefs.triggerMode,
                            showNextImeKey = shouldOfferSwitchingToNextInputMethod(),
                            enterActionLabel = enterActionLabel,
                            savedOffsetXFraction = prefs.floatingMicOffsetXFraction,
                            savedOffsetYDp = prefs.floatingMicOffsetYDp,
                            stageHeight = 250.dp,
                            onPositionCommitted = { xFrac, yDp ->
                                serviceScope.launch {
                                    appContainer.preferencesRepository.setFloatingMicPosition(xFrac, yDp)
                                }
                            },
                            onMicTapToggle = { dictationController.toggleRecording() },
                            onMicHoldStart = { dictationController.startRecording(locked = false) },
                            onMicHoldRelease = { dictationController.onHoldRelease() },
                            onLockHandsFree = { dictationController.lockHandsFree() },
                            onSwitchPanel = { nextMode ->
                                currentPanelMode = nextMode
                                requestInsetsRefresh()
                            },
                            onSwitchToDockedVoice = {
                                serviceScope.launch {
                                    appContainer.preferencesRepository.setFloatingMicWidgetEnabled(false)
                                }
                            },
                            onCycleModel = { cycleActiveReadyModel() },
                            onToggleTriggerMode = { toggleTriggerMode() },
                            onBackspace = { handleBackspace() },
                            onEnter = { handleEnter() },
                            onUndoDictation = { dictationController.undoLastDictation() },
                            onRevertToRaw = { dictationController.revertLastToRaw() },
                            onApplyPolish = { transform -> dictationController.applyPolishTransform(transform) },
                            onNextIme = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    switchToNextInputMethod(false)
                                } else {
                                    @Suppress("DEPRECATION")
                                    switchToNextInputMethod(false)
                                }
                            },
                            onShowImePicker = { showInputMethodPicker() },
                            onOpenSettings = { openCompanionStudio() },
                            onDismissBanner = { dictationController.dismissBanner() },
                            onHapticTick = { performHapticTick() },
                            onTouchableRectsChanged = { rects ->
                                floatingTouchableRects = rects
                                requestInsetsRefresh()
                            },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    } else {
                        HandyKeyKeyboardRoot(
                            panelMode = currentPanelMode,
                            onPanelModeChange = { nextMode ->
                                currentPanelMode = nextMode
                                requestInsetsRefresh()
                            },
                            dictationState = dictationState,
                            activeModel = activeModel,
                            triggerMode = prefs.triggerMode,
                            recentHistory = recentHistory,
                            showNextImeKey = shouldOfferSwitchingToNextInputMethod(),
                            enterActionLabel = enterActionLabel,
                            onMicTapToggle = { dictationController.toggleRecording() },
                            onMicHoldStart = { dictationController.startRecording(locked = false) },
                            onMicHoldRelease = { dictationController.onHoldRelease() },
                            onLockHandsFree = { dictationController.lockHandsFree() },
                            onCycleModel = { cycleActiveReadyModel() },
                            onToggleTriggerMode = { toggleTriggerMode() },
                            onCommitChar = { ch ->
                                dictationController.clearLastCommitted()
                                currentInputConnection?.commitText(ch, 1)
                            },
                            onCommitSwipedWord = { word ->
                                commitSwipedWord(word)
                            },
                            onReplaceLastWord = { previousLength, replacement ->
                                replaceLastSwipedSpan(previousLength, replacement)
                            },
                            onBackspace = { handleBackspace() },
                            onEnter = { handleEnter() },
                            onUndoDictation = { dictationController.undoLastDictation() },
                            onRevertToRaw = { dictationController.revertLastToRaw() },
                            onApplyPolish = { transform -> dictationController.applyPolishTransform(transform) },
                            onPasteHistoryEntry = { entry ->
                                val payload = if (prefs.autoSpaceAfterCommit) "${entry.finalText} " else entry.finalText
                                currentInputConnection?.commitText(payload, 1)
                                currentPanelMode = KeyboardPanelMode.VOICE
                            },
                            onNextIme = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    switchToNextInputMethod(false)
                                } else {
                                    @Suppress("DEPRECATION")
                                    switchToNextInputMethod(false)
                                }
                            },
                            onShowImePicker = { showInputMethodPicker() },
                            onOpenSettings = { openCompanionStudio() },
                            onDismissBanner = { dictationController.dismissBanner() },
                            onHapticTick = { performHapticTick() },
                            onEnableFloatingMic = {
                                serviceScope.launch {
                                    appContainer.preferencesRepository.setFloatingMicWidgetEnabled(true)
                                }
                            },
                            customDictionaryWords = customWords,
                            numericVariant = currentNumericVariant,
                            detectedContextBadge = currentContextBadge,
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        configureTransparentImeWindow()
        releaseModelJob?.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val imeOptions = info?.imeOptions ?: 0
        val imeAction = imeOptions and EditorInfo.IME_MASK_ACTION
        currentEditorImeOptions = imeOptions
        currentEditorInputType = info?.inputType ?: 0
        currentEditorImeAction = imeAction
        val isMultiLine = (currentEditorInputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        enterActionLabel = if (noEnterAction) {
            null
        } else {
            when (imeAction) {
                EditorInfo.IME_ACTION_SEARCH -> "Search"
                EditorInfo.IME_ACTION_SEND -> "Send"
                EditorInfo.IME_ACTION_GO -> "Go"
                EditorInfo.IME_ACTION_NEXT -> if (isMultiLine) null else "Next"
                // Always display the Enter button instead of "Done"
                EditorInfo.IME_ACTION_DONE -> null
                else -> null
            }
        }

        val decision = KeyboardContextDecisionModel.resolve(
            info = info,
            defaultPreference = cachedPrefs.defaultKeyboardView
        )
        currentPanelMode = decision.panelMode
        currentNumericVariant = decision.numericVariant
        currentContextBadge = decision.category.badgeLabel
        requestInsetsRefresh()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        dictationController.cancelAndReset()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        dictationController.cancelAndReset()
        releaseModelJob?.cancel()
        releaseModelJob = serviceScope.launch {
            delay(15_000L)
            appContainer.localVoskSpeechEngine.releaseCachedModel()
            appContainer.localSherpaOnnxSpeechEngine.releaseCachedModel()
        }
    }

    override fun onDestroy() {
        dictationController.cancelAndReset()
        appContainer.localVoskSpeechEngine.releaseCachedModel()
        appContainer.localSherpaOnnxSpeechEngine.releaseCachedModel()
        serviceScope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private fun commitSwipedWord(word: String) {
        val ic = currentInputConnection ?: return
        dictationController.clearLastCommitted()
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val needsLeadingSpace = before.isNotEmpty() && !before[0].isWhitespace() && before[0] != '(' && before[0] != '"' && before[0] != '\''
        val payload = if (needsLeadingSpace) " $word" else word
        ic.commitText(payload, 1)
    }

    private fun replaceLastSwipedSpan(previousLength: Int, replacement: String) {
        val ic = currentInputConnection ?: return
        if (previousLength <= 0) return
        ic.beginBatchEdit()
        ic.deleteSurroundingText(previousLength, 0)
        ic.commitText(replacement, 1)
        ic.endBatchEdit()
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val noEnterAction = (currentEditorImeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val isMultiLine = (currentEditorInputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val shouldPerformExplicitAction = !noEnterAction && when (currentEditorImeAction) {
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_GO -> true
            EditorInfo.IME_ACTION_NEXT -> !isMultiLine
            else -> false
        }
        if (shouldPerformExplicitAction) {
            ic.performEditorAction(currentEditorImeAction)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun cycleActiveReadyModel() {
        serviceScope.launch {
            val downloaded = appContainer.repository.downloadedModels.first()
            val readyIds = buildList {
                add(SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN)
                add(SpeechModelCatalog.MODEL_AICORE_BASIC_EN)
                downloaded.keys.forEach { add(it) }
                add(SpeechModelCatalog.MODEL_ANDROID_FALLBACK_EN)
            }.distinct()

            val currentIdx = readyIds.indexOf(cachedPrefs.activeModelId)
            val nextId = readyIds[(currentIdx + 1) % readyIds.size]
            appContainer.preferencesRepository.setActiveModelId(nextId)
        }
    }

    private fun toggleTriggerMode() {
        serviceScope.launch {
            val next = if (cachedPrefs.triggerMode == DictationTriggerMode.TAP_TO_TOGGLE) {
                DictationTriggerMode.HOLD_TO_TALK
            } else {
                DictationTriggerMode.TAP_TO_TOGGLE
            }
            appContainer.preferencesRepository.setTriggerMode(next)
        }
    }

    private fun openCompanionStudio() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun performHapticTick() {
        if (!cachedPrefs.hapticFeedbackEnabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
