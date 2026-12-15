package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TranscriptionEntryEntity
import com.example.data.model.KeyboardPanelMode
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.model.TextPolishTransform
import com.example.data.preferences.KeyboardPreferences
import com.example.data.repository.DictationStats
import com.example.ime.FloatingMicOverlayStage
import com.example.ime.HandyKeyKeyboardRoot
import com.example.ime.NumericKeypadVariant
import com.example.speech.DictationUiState
import com.example.ui.StudioFieldPreset
import com.example.ui.SystemReadinessState

@Composable
fun StudioScreen(
    readiness: SystemReadinessState,
    preferences: KeyboardPreferences,
    stats: DictationStats,
    scratchpadText: String,
    scratchpadPanelMode: KeyboardPanelMode,
    scratchpadFieldPreset: StudioFieldPreset = StudioFieldPreset.MESSAGE_REPLY,
    scratchpadNumericVariant: NumericKeypadVariant = NumericKeypadVariant.STANDARD,
    scratchpadContextBadge: String? = null,
    dictationState: DictationUiState,
    recentHistory: List<TranscriptionEntryEntity>,
    customImportedModels: List<SpeechModelSpec> = emptyList(),
    isLoadingSampleAudio: Boolean = false,
    sampleAudioError: String? = null,
    onSelectFieldPreset: (StudioFieldPreset) -> Unit = {},
    onRequestMicPermission: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onNavigateToModels: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onScratchpadTextChange: (String) -> Unit,
    onClearScratchpad: () -> Unit,
    onTestSampleVoice: () -> Unit = {},
    onTestTtsVoice: () -> Unit = {},
    onPickWavFile: () -> Unit = {},
    onDismissSampleAudioError: () -> Unit = {},
    onPanelModeChange: (KeyboardPanelMode) -> Unit,
    onMicTapToggle: () -> Unit,
    onMicHoldStart: () -> Unit,
    onMicHoldRelease: () -> Unit,
    onLockHandsFree: () -> Unit,
    onCycleModel: () -> Unit,
    onToggleTriggerMode: () -> Unit,
    onCommitChar: (String) -> Unit,
    onCommitSwipedWord: (String) -> Unit = { word -> onCommitChar("$word ") },
    onReplaceLastWord: (Int, String) -> Unit = { _, _ -> },
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onUndoDictation: () -> Unit,
    onRevertToRaw: () -> Unit = {},
    onApplyPolish: (TextPolishTransform) -> Unit,
    onPasteHistory: (TranscriptionEntryEntity) -> Unit,
    onDismissBanner: () -> Unit,
    onHapticTick: () -> Unit,
    onSetFloatingMicWidget: (Boolean) -> Unit = {},
    onSaveFloatingMicPosition: (Float, Float) -> Unit = { _, _ -> },
    customDictionaryWords: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeModel = SpeechModelCatalog.findById(preferences.activeModelId, customImportedModels)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Studio Banner
            item {
                StudioHeroCard(
                    activeModelName = activeModel.displayName,
                    activeModelBadge = activeModel.shortBadge,
                    onOpenModels = onNavigateToModels
                )
            }

            // Local Velocity Telemetry (Wispr-inspired, 100% on-device)
            item {
                VelocityTelemetryRow(stats = stats)
            }

            // 3-Step Readiness Checklist
            item {
                KeyboardReadinessCard(
                    readiness = readiness,
                    onRequestMicPermission = onRequestMicPermission,
                    onOpenImeSettings = onOpenImeSettings,
                    onOpenImePicker = onOpenImePicker
                )
            }

            // Live Dictation Scratchpad + Embedded Interactive Keyboard Deck
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.test_pad_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (scratchpadText.isNotBlank()) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("OpenKey", scratchpadText))
                                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("scratchpad_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.action_copy),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = onClearScratchpad,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("scratchpad_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = stringResource(R.string.action_clear),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.action_clear),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Internal Audio Self-Test Bar (runs real 16kHz PCM speech through the active local model)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InternalAudioTestChip(
                                    label = if (isLoadingSampleAudio) "Loading…" else "Sample Voice",
                                    icon = Icons.Filled.PlayArrow,
                                    accent = MaterialTheme.colorScheme.secondary,
                                    isBusy = isLoadingSampleAudio,
                                    testTag = "test_sample_voice_button",
                                    onClick = onTestSampleVoice
                                )
                                InternalAudioTestChip(
                                    label = "TTS Voice",
                                    icon = Icons.Filled.RecordVoiceOver,
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    isBusy = false,
                                    enabled = !isLoadingSampleAudio,
                                    testTag = "test_tts_voice_button",
                                    onClick = onTestTtsVoice
                                )
                                InternalAudioTestChip(
                                    label = "Pick .wav",
                                    icon = Icons.Filled.AudioFile,
                                    accent = MaterialTheme.colorScheme.primary,
                                    isBusy = false,
                                    enabled = !isLoadingSampleAudio,
                                    testTag = "test_pick_wav_button",
                                    onClick = onPickWavFile
                                )
                            }

                            if (!sampleAudioError.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onDismissSampleAudioError)
                                ) {
                                    Text(
                                        text = sampleAudioError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Smart Context Decision Model Tester (simulates Message vs Address Bar vs Calculator vs Search)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudioFieldPreset.entries.forEach { preset ->
                                val isSelected = preset == scratchpadFieldPreset
                                val icon = when (preset) {
                                    StudioFieldPreset.MESSAGE_REPLY -> Icons.Filled.ChatBubbleOutline
                                    StudioFieldPreset.ADDRESS_BAR -> Icons.Filled.Language
                                    StudioFieldPreset.CALCULATOR -> Icons.Filled.Calculate
                                    StudioFieldPreset.SEARCH_BAR -> Icons.Filled.Search
                                }
                                Surface(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .testTag("context_preset_${preset.name.lowercase()}")
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            onHapticTick()
                                            onSelectFieldPreset(preset)
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    },
                                    border = if (isSelected) {
                                        null
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = preset.label,
                                            tint = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val fieldKeyboardOptions = when (scratchpadFieldPreset) {
                            StudioFieldPreset.MESSAGE_REPLY -> KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Send
                            )
                            StudioFieldPreset.ADDRESS_BAR -> KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            )
                            StudioFieldPreset.CALCULATOR -> KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            )
                            StudioFieldPreset.SEARCH_BAR -> KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Search
                            )
                        }

                        OutlinedTextField(
                            value = scratchpadText,
                            onValueChange = onScratchpadTextChange,
                            singleLine = scratchpadFieldPreset != StudioFieldPreset.MESSAGE_REPLY,
                            keyboardOptions = fieldKeyboardOptions,
                            placeholder = {
                                Text(
                                    text = scratchpadFieldPreset.placeholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .height(if (scratchpadFieldPreset == StudioFieldPreset.MESSAGE_REPLY) 110.dp else 64.dp)
                                .testTag("live_scratchpad_input"),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Interactive Floating Mic Widget OR Docked Keyboard Deck
                        if (preferences.floatingMicWidgetEnabled && scratchpadPanelMode == KeyboardPanelMode.VOICE) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.surfaceContainerLowest,
                                                MaterialTheme.colorScheme.surfaceContainer
                                            )
                                        )
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (preferences.triggerMode == com.example.data.model.DictationTriggerMode.TAP_TO_TOGGLE) {
                                            stringResource(R.string.floating_mic_hint)
                                        } else {
                                            stringResource(R.string.floating_mic_hold_hint)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { onSetFloatingMicWidget(false) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("studio_switch_docked_button")
                                    ) {
                                        Text(
                                            text = "Full Deck",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }

                                FloatingMicOverlayStage(
                                    dictationState = dictationState,
                                    activeModel = activeModel,
                                    speechLanguageCode = preferences.speechLanguageCode,
                                    triggerMode = preferences.triggerMode,
                                    showNextImeKey = false,
                                    enterActionLabel = scratchpadFieldPreset.enterActionLabel,
                                    savedOffsetXFraction = preferences.floatingMicOffsetXFraction,
                                    savedOffsetYDp = preferences.floatingMicOffsetYDp,
                                    stageHeight = 188.dp,
                                    onPositionCommitted = onSaveFloatingMicPosition,
                                    onMicTapToggle = {
                                        if (!readiness.hasMicPermission) {
                                            onRequestMicPermission()
                                        } else {
                                            onMicTapToggle()
                                        }
                                    },
                                    onMicHoldStart = {
                                        if (!readiness.hasMicPermission) {
                                            onRequestMicPermission()
                                        } else {
                                            onMicHoldStart()
                                        }
                                    },
                                    onMicHoldRelease = onMicHoldRelease,
                                    onLockHandsFree = onLockHandsFree,
                                    onSwitchPanel = onPanelModeChange,
                                    onSwitchToDockedVoice = { onSetFloatingMicWidget(false) },
                                    onCycleModel = onCycleModel,
                                    onToggleTriggerMode = onToggleTriggerMode,
                                    onBackspace = onBackspace,
                                    onEnter = onEnter,
                                    onUndoDictation = onUndoDictation,
                                    onRevertToRaw = onRevertToRaw,
                                    onApplyPolish = onApplyPolish,
                                    onNextIme = onOpenImePicker,
                                    onShowImePicker = onOpenImePicker,
                                    onOpenSettings = onNavigateToSettings,
                                    onDismissBanner = onDismissBanner,
                                    onHapticTick = onHapticTick
                                )
                            }
                        } else {
                            HandyKeyKeyboardRoot(
                                panelMode = scratchpadPanelMode,
                                onPanelModeChange = onPanelModeChange,
                                dictationState = dictationState,
                                activeModel = activeModel,
                                triggerMode = preferences.triggerMode,
                                recentHistory = recentHistory,
                                showNextImeKey = false,
                                enterActionLabel = scratchpadFieldPreset.enterActionLabel,
                                numericVariant = scratchpadNumericVariant,
                                detectedContextBadge = scratchpadContextBadge,
                                onMicTapToggle = {
                                    if (!readiness.hasMicPermission) {
                                        onRequestMicPermission()
                                    } else {
                                        onMicTapToggle()
                                    }
                                },
                                onMicHoldStart = {
                                    if (!readiness.hasMicPermission) {
                                        onRequestMicPermission()
                                    } else {
                                        onMicHoldStart()
                                    }
                                },
                                onMicHoldRelease = onMicHoldRelease,
                                onLockHandsFree = onLockHandsFree,
                                onCycleModel = onCycleModel,
                                onToggleTriggerMode = onToggleTriggerMode,
                                onCommitChar = onCommitChar,
                                onCommitSwipedWord = onCommitSwipedWord,
                                onReplaceLastWord = onReplaceLastWord,
                                onBackspace = onBackspace,
                                onEnter = onEnter,
                                onUndoDictation = onUndoDictation,
                                onRevertToRaw = onRevertToRaw,
                                onApplyPolish = onApplyPolish,
                                onPasteHistoryEntry = onPasteHistory,
                                onNextIme = onOpenImePicker,
                                onShowImePicker = onOpenImePicker,
                                onOpenSettings = onNavigateToSettings,
                                onDismissBanner = onDismissBanner,
                                onHapticTick = onHapticTick,
                                onEnableFloatingMic = { onSetFloatingMicWidget(true) },
                                customDictionaryWords = customDictionaryWords,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun StudioHeroCard(
    activeModelName: String,
    activeModelBadge: String,
    onOpenModels: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "100% LOCAL · OPEN SOURCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_openkey_mic),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OpenKey Studio",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.studio_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .testTag("hero_active_model_chip")
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenModels),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = activeModelBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeModelName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VelocityTelemetryRow(stats: DictationStats) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TelemetryTile(
            label = "WORDS DICTATED",
            value = stats.totalWords.toString(),
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        TelemetryTile(
            label = "AVG SPEED",
            value = if (stats.averageWpm > 0) "${stats.averageWpm} WPM" else "-- WPM",
            accent = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f)
        )
        TelemetryTile(
            label = "LOCAL CLIPS",
            value = stats.totalSessions.toString(),
            accent = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun KeyboardReadinessCard(
    readiness: SystemReadinessState,
    onRequestMicPermission: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit
) {
    val readyCount = listOf(
        readiness.hasMicPermission,
        readiness.isKeyboardEnabled,
        readiness.isKeyboardSelected
    ).count { it }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = stringResource(R.string.setup_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "$readyCount / 3 READY",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (readyCount == 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                )
            }

            ReadinessStepRow(
                title = stringResource(R.string.setup_step_mic),
                completed = readiness.hasMicPermission,
                actionLabel = stringResource(R.string.action_grant_mic),
                testTag = "setup_mic_button",
                isPrimary = !readiness.hasMicPermission,
                onClick = onRequestMicPermission
            )
            ReadinessStepRow(
                title = stringResource(R.string.setup_step_enable),
                completed = readiness.isKeyboardEnabled,
                actionLabel = stringResource(R.string.action_open_ime_settings),
                testTag = "setup_enable_ime_button",
                isPrimary = readiness.hasMicPermission && !readiness.isKeyboardEnabled,
                onClick = onOpenImeSettings
            )
            ReadinessStepRow(
                title = stringResource(R.string.setup_step_select),
                completed = readiness.isKeyboardSelected,
                actionLabel = stringResource(R.string.action_switch_ime),
                testTag = "setup_select_ime_button",
                isPrimary = readiness.hasMicPermission && readiness.isKeyboardEnabled && !readiness.isKeyboardSelected,
                onClick = onOpenImePicker
            )
        }
    }
}

@Composable
private fun ReadinessStepRow(
    title: String,
    completed: Boolean,
    actionLabel: String,
    testTag: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (completed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (completed) {
            Text(
                text = "DONE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        } else if (isPrimary) {
            Button(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            OutlinedButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun InternalAudioTestChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    isBusy: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled && !isBusy, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.55f else 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = accent
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
