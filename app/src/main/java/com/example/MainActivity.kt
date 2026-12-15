package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.HandyKeyViewModel
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.HandyKeyTheme
import com.example.ui.theme.resolveDarkTheme

private enum class StudioDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    STUDIO(R.string.nav_studio, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_studio"),
    MODELS(R.string.nav_models, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_models"),
    VAULT(R.string.nav_history, Icons.Filled.History, Icons.Outlined.History, "nav_vault"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HandyKeyCompanionApp(
                onUpdateSystemBars = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun HandyKeyCompanionApp(
    onUpdateSystemBars: (Boolean) -> Unit,
    viewModel: HandyKeyViewModel = viewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isDarkTheme = resolveDarkTheme(preferences.themeMode)

    DisposableEffect(isDarkTheme) {
        onUpdateSystemBars(isDarkTheme)
        onDispose {}
    }

    HandyKeyTheme(
        themeMode = preferences.themeMode,
        dynamicColor = preferences.dynamicColorEnabled
    ) {
        HandyKeyCompanionShell(
            preferences = preferences,
            viewModel = viewModel
        )
    }
}

@Composable
private fun HandyKeyCompanionShell(
    preferences: com.example.data.preferences.KeyboardPreferences,
    viewModel: HandyKeyViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTab by rememberSaveable { mutableStateOf(StudioDestination.STUDIO) }
    val readiness by viewModel.readiness.collectAsStateWithLifecycle()
    val stats by viewModel.dictationStats.collectAsStateWithLifecycle()
    val aiCoreState by viewModel.aiCoreState.collectAsStateWithLifecycle()
    val downloadedModels by viewModel.downloadedModels.collectAsStateWithLifecycle()
    val customImportedModels by viewModel.customImportedModels.collectAsStateWithLifecycle()
    val localDownloadStates by viewModel.localDownloadStates.collectAsStateWithLifecycle()
    val hfImportState by viewModel.hfImportState.collectAsStateWithLifecycle()
    val transcriptions by viewModel.transcriptions.collectAsStateWithLifecycle()
    val recentTranscriptions by viewModel.recentTranscriptions.collectAsStateWithLifecycle()
    val dictionaryRules by viewModel.dictionaryRules.collectAsStateWithLifecycle()
    val scratchpadText by viewModel.scratchpadText.collectAsStateWithLifecycle()
    val scratchpadPanelMode by viewModel.scratchpadPanelMode.collectAsStateWithLifecycle()
    val scratchpadFieldPreset by viewModel.scratchpadFieldPreset.collectAsStateWithLifecycle()
    val scratchpadNumericVariant by viewModel.scratchpadNumericVariant.collectAsStateWithLifecycle()
    val scratchpadContextBadge by viewModel.scratchpadContextBadge.collectAsStateWithLifecycle()
    val dictationState by viewModel.scratchpadDictationState.collectAsStateWithLifecycle()
    val vaultBanner by viewModel.vaultStatusBanner.collectAsStateWithLifecycle()
    val isLoadingSampleAudio by viewModel.isLoadingSampleAudio.collectAsStateWithLifecycle()
    val sampleAudioError by viewModel.sampleAudioError.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemReadiness()
    }

    val wavPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.testWithPickedWavUri(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemReadiness()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentTab != StudioDestination.STUDIO) {
        currentTab = StudioDestination.STUDIO
    }

    val performHaptic: () -> Unit = {
        if (preferences.hapticFeedbackEnabled) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vibrator?.vibrate(VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    val openImeSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
    }

    val openImePicker: () -> Unit = {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        StudioDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        StudioDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                when (currentTab) {
                    StudioDestination.STUDIO -> StudioScreen(
                        readiness = readiness,
                        preferences = preferences,
                        stats = stats,
                        scratchpadText = scratchpadText,
                        scratchpadPanelMode = scratchpadPanelMode,
                        scratchpadFieldPreset = scratchpadFieldPreset,
                        scratchpadNumericVariant = scratchpadNumericVariant,
                        scratchpadContextBadge = scratchpadContextBadge,
                        dictationState = dictationState,
                        recentHistory = recentTranscriptions,
                        customImportedModels = customImportedModels,
                        isLoadingSampleAudio = isLoadingSampleAudio,
                        sampleAudioError = sampleAudioError,
                        onSelectFieldPreset = viewModel::selectStudioFieldPreset,
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenImeSettings = openImeSettings,
                        onOpenImePicker = openImePicker,
                        onNavigateToModels = { currentTab = StudioDestination.MODELS },
                        onNavigateToSettings = { currentTab = StudioDestination.SETTINGS },
                        onScratchpadTextChange = viewModel::setScratchpadText,
                        onClearScratchpad = viewModel::clearScratchpad,
                        onTestSampleVoice = viewModel::testWithSampleHumanSpeech,
                        onTestTtsVoice = viewModel::testWithTtsSpeech,
                        onPickWavFile = {
                            wavPickerLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/wave", "audio/*"))
                        },
                        onDismissSampleAudioError = viewModel::dismissSampleAudioError,
                        onPanelModeChange = viewModel::setScratchpadPanelMode,
                        onMicTapToggle = { viewModel.scratchpadDictationController.toggleRecording() },
                        onMicHoldStart = { viewModel.scratchpadDictationController.startRecording(locked = false) },
                        onMicHoldRelease = { viewModel.scratchpadDictationController.onHoldRelease() },
                        onLockHandsFree = { viewModel.scratchpadDictationController.lockHandsFree() },
                        onCycleModel = viewModel::cycleReadyModel,
                        onToggleTriggerMode = viewModel::toggleTriggerMode,
                        onCommitChar = viewModel::appendScratchpadChar,
                        onCommitSwipedWord = viewModel::commitSwipedWordToScratchpad,
                        onReplaceLastWord = viewModel::replaceLastScratchpadWord,
                        onBackspace = viewModel::backspaceScratchpad,
                        onEnter = { viewModel.appendScratchpadChar("\n") },
                        onUndoDictation = { viewModel.scratchpadDictationController.undoLastDictation() },
                        onRevertToRaw = { viewModel.scratchpadDictationController.revertLastToRaw() },
                        onApplyPolish = { viewModel.scratchpadDictationController.applyPolishTransform(it) },
                        onPasteHistory = viewModel::pasteHistoryToScratchpad,
                        onDismissBanner = { viewModel.scratchpadDictationController.dismissBanner() },
                        onHapticTick = performHaptic,
                        onSetFloatingMicWidget = viewModel::setFloatingMicWidgetEnabled,
                        onSaveFloatingMicPosition = viewModel::setFloatingMicPosition,
                        customDictionaryWords = dictionaryRules
                            .asSequence()
                            .filter { it.isEnabled }
                            .flatMap { listOf(it.spokenTrigger, it.replacementText) }
                            .flatMap { it.split(' ') }
                            .map { it.trim() }
                            .filter { it.length >= 2 }
                            .distinct()
                            .toList(),
                        modifier = Modifier.weight(1f)
                    )

                    StudioDestination.MODELS -> ModelsScreen(
                        activeModelId = preferences.activeModelId,
                        speechLanguageCode = preferences.speechLanguageCode,
                        aiCoreState = aiCoreState,
                        downloadedModels = downloadedModels,
                        customImportedModels = customImportedModels,
                        localDownloadStates = localDownloadStates,
                        hfImportState = hfImportState,
                        onRefreshAiCore = viewModel::refreshAiCoreCapabilities,
                        onSelectModel = viewModel::selectActiveModel,
                        onSelectSpeechLanguage = viewModel::setSpeechLanguageCode,
                        onDownloadAiCoreSpeech = viewModel::downloadAiCoreSpeech,
                        onDownloadAiCoreProofreader = viewModel::downloadAiCoreProofreader,
                        onDownloadAiCoreRewriter = viewModel::downloadAiCoreRewriter,
                        onStartLocalDownload = viewModel::startLocalModelDownload,
                        onCancelLocalDownload = viewModel::cancelLocalModelDownload,
                        onDeleteLocalModel = viewModel::deleteLocalModel,
                        onImportHuggingFaceRepo = viewModel::importCustomHuggingFaceRepo,
                        onDismissHfImportStatus = viewModel::dismissHfImportStatus,
                        modifier = Modifier.weight(1f)
                    )

                    StudioDestination.VAULT -> VaultScreen(
                        transcriptions = transcriptions,
                        dictionaryRules = dictionaryRules,
                        statusBanner = vaultBanner,
                        onDismissBanner = viewModel::dismissVaultBanner,
                        onTogglePin = viewModel::togglePinTranscription,
                        onDeleteTranscription = viewModel::deleteTranscription,
                        onClearAllHistory = viewModel::clearHistory,
                        onPolishTranscription = viewModel::polishHistoryEntry,
                        onRevertToRaw = viewModel::revertHistoryEntryToRaw,
                        onAddDictionaryRule = viewModel::addDictionaryRule,
                        onToggleDictionaryRule = viewModel::toggleDictionaryRule,
                        onDeleteDictionaryRule = viewModel::deleteDictionaryRule,
                        modifier = Modifier.weight(1f)
                    )

                    StudioDestination.SETTINGS -> SettingsScreen(
                        preferences = preferences,
                        aiCoreState = aiCoreState,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetDynamicColor = viewModel::setDynamicColorEnabled,
                        onSetTriggerMode = viewModel::setTriggerMode,
                        onSetDefaultKeyboardView = viewModel::setDefaultKeyboardView,
                        onSetFloatingMicWidget = viewModel::setFloatingMicWidgetEnabled,
                        onSetRemoveFillerWords = viewModel::setRemoveFillerWords,
                        onSetAutoProofread = viewModel::setAutoProofread,
                        onSetPostProcessingStrictness = viewModel::setPostProcessingStrictness,
                        onDownloadAiCoreProofreader = viewModel::downloadAiCoreProofreader,
                        onSetLivePartialComposing = viewModel::setLivePartialComposing,
                        onSetAutoSpace = viewModel::setAutoSpace,
                        onSetHapticFeedback = viewModel::setHapticFeedback,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
