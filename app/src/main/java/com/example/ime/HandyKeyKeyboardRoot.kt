package com.example.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TranscriptionEntryEntity
import com.example.data.model.DictationTriggerMode
import com.example.data.model.KeyboardPanelMode
import com.example.data.model.SpeechModelSpec
import com.example.data.model.TextPolishTransform
import com.example.speech.DictationStatus
import com.example.speech.DictationUiState
import java.util.Locale
import kotlin.math.sin

@Composable
fun HandyKeyKeyboardRoot(
    panelMode: KeyboardPanelMode,
    onPanelModeChange: (KeyboardPanelMode) -> Unit,
    dictationState: DictationUiState,
    activeModel: SpeechModelSpec,
    triggerMode: DictationTriggerMode,
    recentHistory: List<TranscriptionEntryEntity>,
    showNextImeKey: Boolean,
    enterActionLabel: String?,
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
    onPasteHistoryEntry: (TranscriptionEntryEntity) -> Unit,
    onNextIme: () -> Unit,
    onShowImePicker: () -> Unit = onNextIme,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onHapticTick: () -> Unit,
    onEnableFloatingMic: (() -> Unit)? = null,
    customDictionaryWords: List<String> = emptyList(),
    numericVariant: NumericKeypadVariant = NumericKeypadVariant.STANDARD,
    detectedContextBadge: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // Top Utility Strip
            KeyboardUtilityStrip(
                panelMode = panelMode,
                activeModel = activeModel,
                detectedContextBadge = detectedContextBadge,
                showNextImeKey = showNextImeKey,
                onSwitchVoiceOrQwerty = {
                    onHapticTick()
                    val next = if (panelMode == KeyboardPanelMode.VOICE) {
                        KeyboardPanelMode.QWERTY
                    } else {
                        KeyboardPanelMode.VOICE
                    }
                    onPanelModeChange(next)
                },
                onToggleHistory = {
                    onHapticTick()
                    onPanelModeChange(
                        if (panelMode == KeyboardPanelMode.HISTORY) KeyboardPanelMode.VOICE
                        else KeyboardPanelMode.HISTORY
                    )
                },
                onTogglePolish = {
                    onHapticTick()
                    onPanelModeChange(
                        if (panelMode == KeyboardPanelMode.POLISH) KeyboardPanelMode.VOICE
                        else KeyboardPanelMode.POLISH
                    )
                },
                onCycleModel = {
                    onHapticTick()
                    onCycleModel()
                },
                onNextIme = {
                    onHapticTick()
                    onNextIme()
                },
                onOpenSettings = {
                    onHapticTick()
                    onOpenSettings()
                }
            )

            // Live Partial Preview OR Post-Commit Undo/Polish Strip OR Error/Info Notice
            KeyboardDynamicFeedbackStrip(
                dictationState = dictationState,
                onUndo = {
                    onHapticTick()
                    onUndoDictation()
                },
                onRevertToRaw = {
                    onHapticTick()
                    onRevertToRaw()
                },
                onQuickPolish = { transform ->
                    onHapticTick()
                    onApplyPolish(transform)
                },
                onDismiss = onDismissBanner
            )

            // Main Keyboard Surface
            AnimatedContent(
                targetState = panelMode,
                transitionSpec = {
                    fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(tween(130))
                },
                label = "keyboard_panel_transition"
            ) { mode ->
                when (mode) {
                    KeyboardPanelMode.VOICE -> VoiceDeckPanel(
                        dictationState = dictationState,
                        triggerMode = triggerMode,
                        enterActionLabel = enterActionLabel,
                        onMicTapToggle = {
                            onHapticTick()
                            onMicTapToggle()
                        },
                        onMicHoldStart = {
                            onHapticTick()
                            onMicHoldStart()
                        },
                        onMicHoldRelease = onMicHoldRelease,
                        onLockHandsFree = {
                            onHapticTick()
                            onLockHandsFree()
                        },
                        onToggleTriggerMode = {
                            onHapticTick()
                            onToggleTriggerMode()
                        },
                        onCommitChar = {
                            onHapticTick()
                            onCommitChar(it)
                        },
                        onBackspace = {
                            onHapticTick()
                            onBackspace()
                        },
                        onEnter = {
                            onHapticTick()
                            onEnter()
                        },
                        onShowImePicker = {
                            onHapticTick()
                            onShowImePicker()
                        },
                        onEnableFloatingMic = onEnableFloatingMic?.let { cb ->
                            {
                                onHapticTick()
                                cb()
                            }
                        }
                    )

                    KeyboardPanelMode.QWERTY -> TactileQwertyKeypad(
                        isSymbolsLayer = false,
                        activeModelBadge = activeModel.shortBadge,
                        enterActionLabel = enterActionLabel,
                        onCommitChar = onCommitChar,
                        onCommitSwipedWord = onCommitSwipedWord,
                        onReplaceLastWord = onReplaceLastWord,
                        onBackspace = onBackspace,
                        onEnter = onEnter,
                        onToggleSymbols = { onPanelModeChange(KeyboardPanelMode.SYMBOLS) },
                        onShowImePicker = onShowImePicker,
                        onHapticTick = onHapticTick,
                        customDictionaryWords = customDictionaryWords
                    )

                    KeyboardPanelMode.SYMBOLS -> TactileQwertyKeypad(
                        isSymbolsLayer = true,
                        activeModelBadge = activeModel.shortBadge,
                        enterActionLabel = enterActionLabel,
                        onCommitChar = onCommitChar,
                        onCommitSwipedWord = onCommitSwipedWord,
                        onReplaceLastWord = onReplaceLastWord,
                        onBackspace = onBackspace,
                        onEnter = onEnter,
                        onToggleSymbols = { onPanelModeChange(KeyboardPanelMode.QWERTY) },
                        onShowImePicker = onShowImePicker,
                        onHapticTick = onHapticTick,
                        customDictionaryWords = customDictionaryWords
                    )

                    KeyboardPanelMode.NUMERIC -> TactileNumericKeypad(
                        variant = numericVariant,
                        enterActionLabel = enterActionLabel,
                        onCommitChar = onCommitChar,
                        onBackspace = onBackspace,
                        onEnter = onEnter,
                        onSwitchToQwerty = { onPanelModeChange(KeyboardPanelMode.QWERTY) },
                        onShowImePicker = onShowImePicker,
                        onHapticTick = onHapticTick
                    )

                    KeyboardPanelMode.HISTORY -> InlineHistoryPanel(
                        entries = recentHistory,
                        onPaste = { entry ->
                            onHapticTick()
                            onPasteHistoryEntry(entry)
                        },
                        onClose = { onPanelModeChange(KeyboardPanelMode.VOICE) }
                    )

                    KeyboardPanelMode.POLISH -> InlinePolishPanel(
                        dictationState = dictationState,
                        onApplyTransform = { transform ->
                            onHapticTick()
                            onApplyPolish(transform)
                        },
                        onClose = { onPanelModeChange(KeyboardPanelMode.VOICE) }
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyboardUtilityStrip(
    panelMode: KeyboardPanelMode,
    activeModel: SpeechModelSpec,
    detectedContextBadge: String?,
    showNextImeKey: Boolean,
    onSwitchVoiceOrQwerty: () -> Unit,
    onToggleHistory: () -> Unit,
    onTogglePolish: () -> Unit,
    onCycleModel: () -> Unit,
    onNextIme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Voice <-> ABC Mode Pill
        val isVoice = panelMode == KeyboardPanelMode.VOICE
        Surface(
            modifier = Modifier
                .height(36.dp)
                .testTag("kb_mode_switch")
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onSwitchVoiceOrQwerty),
            shape = RoundedCornerShape(18.dp),
            color = if (isVoice) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isVoice) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = stringResource(R.string.cd_switch_qwerty),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_openkey_mic),
                        contentDescription = stringResource(R.string.cd_switch_voice),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = if (isVoice) "ABC" else "Voice",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isVoice) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }
        }

        // Active Model Quick-Cycle Pill
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .testTag("kb_cycle_model")
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onCycleModel),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = activeModel.shortBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detectedContextBadge ?: activeModel.languageLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (detectedContextBadge != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // AI Core Polish Button
        UtilityIconChip(
            icon = Icons.Filled.AutoFixHigh,
            contentDescription = stringResource(R.string.cd_open_polish),
            isSelected = panelMode == KeyboardPanelMode.POLISH,
            testTag = "kb_polish_button",
            onClick = onTogglePolish
        )

        // Quick-Paste History Button
        UtilityIconChip(
            icon = Icons.Filled.History,
            contentDescription = stringResource(R.string.cd_open_history),
            isSelected = panelMode == KeyboardPanelMode.HISTORY,
            testTag = "kb_history_button",
            onClick = onToggleHistory
        )

        if (showNextImeKey) {
            UtilityIconChip(
                icon = Icons.Filled.Language,
                contentDescription = stringResource(R.string.cd_next_keyboard),
                isSelected = false,
                testTag = "kb_next_ime_button",
                onClick = onNextIme
            )
        }

        UtilityIconChip(
            icon = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.cd_open_settings),
            isSelected = false,
            testTag = "kb_settings_button",
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun UtilityIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isSelected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(36.dp)
            .testTag(testTag)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (isSelected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun KeyboardDynamicFeedbackStrip(
    dictationState: DictationUiState,
    onUndo: () -> Unit,
    onRevertToRaw: () -> Unit,
    onQuickPolish: (TextPolishTransform) -> Unit,
    onDismiss: () -> Unit
) {
    val showLivePartial = dictationState.isRecording || dictationState.partialText.isNotBlank()
    val showError = !dictationState.errorMessage.isNullOrBlank()
    val showBusy = dictationState.status == DictationStatus.PROCESSING ||
        dictationState.status == DictationStatus.POLISHING
    val showPostCommitBar = !showLivePartial && !showError && !showBusy && dictationState.lastCommittedLength > 0

    AnimatedVisibility(visible = showLivePartial || showError || showBusy || showPostCommitBar || !dictationState.infoNotice.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            when {
                showError -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = dictationState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                showLivePartial -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            text = dictationState.partialText.ifBlank {
                                if (dictationState.status == DictationStatus.PREPARING) {
                                    "Initializing local speech model…"
                                } else {
                                    stringResource(R.string.kb_listening)
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatTimer(dictationState.elapsedMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                dictationState.status == DictationStatus.PROCESSING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = dictationState.infoNotice?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.kb_processing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                dictationState.status == DictationStatus.POLISHING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = stringResource(R.string.kb_polishing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                showPostCommitBar -> {
                    val canRevertToRaw = !dictationState.lastRawText.isNullOrBlank() &&
                        dictationState.lastRawText != dictationState.lastCommittedText
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickStripPill(
                            label = stringResource(R.string.kb_undo_dictation),
                            icon = Icons.AutoMirrored.Filled.Undo,
                            accent = MaterialTheme.colorScheme.primary,
                            testTag = "kb_undo_chip",
                            onClick = onUndo
                        )
                        if (canRevertToRaw) {
                            QuickStripPill(
                                label = stringResource(R.string.kb_use_raw),
                                icon = null,
                                accent = MaterialTheme.colorScheme.secondary,
                                testTag = "kb_raw_chip",
                                onClick = onRevertToRaw
                            )
                        }
                        QuickStripPill(
                            label = stringResource(R.string.kb_proofread),
                            icon = Icons.Filled.AutoFixHigh,
                            accent = MaterialTheme.colorScheme.tertiary,
                            testTag = "kb_proofread_chip",
                            onClick = { onQuickPolish(TextPolishTransform.PROOFREAD) }
                        )
                        QuickStripPill(
                            label = stringResource(R.string.kb_tone_shorten),
                            icon = null,
                            accent = MaterialTheme.colorScheme.secondary,
                            testTag = "kb_shorten_chip",
                            onClick = { onQuickPolish(TextPolishTransform.SHORTEN) }
                        )
                        QuickStripPill(
                            label = stringResource(R.string.kb_tone_professional),
                            icon = null,
                            accent = MaterialTheme.colorScheme.secondary,
                            testTag = "kb_formal_chip",
                            onClick = { onQuickPolish(TextPolishTransform.PROFESSIONAL) }
                        )
                        QuickStripPill(
                            label = stringResource(R.string.kb_tone_friendly),
                            icon = null,
                            accent = MaterialTheme.colorScheme.secondary,
                            testTag = "kb_friendly_chip",
                            onClick = { onQuickPolish(TextPolishTransform.FRIENDLY) }
                        )
                    }
                }

                !dictationState.infoNotice.isNullOrBlank() -> {
                    Text(
                        text = dictationState.infoNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStripPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(30.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun VoiceDeckPanel(
    dictationState: DictationUiState,
    triggerMode: DictationTriggerMode,
    enterActionLabel: String?,
    onMicTapToggle: () -> Unit,
    onMicHoldStart: () -> Unit,
    onMicHoldRelease: () -> Unit,
    onLockHandsFree: () -> Unit,
    onToggleTriggerMode: () -> Unit,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onShowImePicker: () -> Unit,
    onEnableFloatingMic: (() -> Unit)? = null
) {
    val isListening = dictationState.isRecording
    val animatedAmp by animateFloatAsState(
        targetValue = if (isListening) dictationState.amplitudeLevel.coerceIn(0.1f, 1f) else 0.06f,
        animationSpec = tween(90),
        label = "voice_amp"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(222.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Acoustic Waveform Meter + Trigger Mode Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("kb_trigger_mode_pill")
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleTriggerMode),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (triggerMode == DictationTriggerMode.TAP_TO_TOGGLE) "TAP MODE" else "HOLD MODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onEnableFloatingMic != null) {
                    Surface(
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("kb_enable_floating_pill")
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEnableFloatingMic),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "FLOAT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            AcousticWaveformBars(
                amplitude = animatedAmp,
                isActive = isListening,
                activeColor = MaterialTheme.colorScheme.primary,
                idleColor = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .padding(horizontal = 12.dp)
            )

            // Hands-Free Lock Chip (active when listening in Hold mode, or shows locked badge)
            if (isListening && triggerMode == DictationTriggerMode.HOLD_TO_TALK) {
                Surface(
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("kb_lock_handsfree")
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onLockHandsFree),
                    shape = RoundedCornerShape(14.dp),
                    color = if (dictationState.isHandsFreeLocked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (dictationState.isHandsFreeLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = stringResource(R.string.kb_lock_handsfree),
                            tint = if (dictationState.isHandsFreeLocked) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.kb_lock_handsfree),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dictationState.isHandsFreeLocked) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            } else {
                Text(
                    text = dictationState.activeEngineLabel.ifBlank { "LOCAL" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // Center Row: Side ergonomic keys flanking Hero Coral Mic Pad
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left Side Quick Keys: Punctuation + Space
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.width(66.dp)
            ) {
                VoiceSideKey(
                    label = ",  .",
                    testTag = "voice_punct_key",
                    onClick = { onCommitChar(". ") }
                )
                var voiceSpacePressed by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("voice_space_key")
                        .spacebarLongPressImeGesture(
                            onPressedChange = { voiceSpacePressed = it },
                            onSpaceTap = { onCommitChar(" ") },
                            onLongPressOpenImePicker = onShowImePicker
                        ),
                    shape = RoundedCornerShape(14.dp),
                    color = if (voiceSpacePressed) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SpaceBar,
                            contentDescription = stringResource(R.string.cd_space),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Hero Coral Microphone Pad
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(126.dp)
            ) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val primaryGlow = MaterialTheme.colorScheme.primaryContainer

                if (isListening) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = size.minDimension / 2f
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.14f),
                            radius = baseRadius * pulseScale * (0.9f + animatedAmp * 0.18f)
                        )
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.24f),
                            radius = baseRadius * 0.84f * (0.94f + animatedAmp * 0.12f)
                        )
                    }
                }

                val latestTriggerMode by rememberUpdatedState(triggerMode)
                val latestIsListening by rememberUpdatedState(isListening)
                val latestIsLocked by rememberUpdatedState(dictationState.isHandsFreeLocked)
                val latestTapToggle by rememberUpdatedState(onMicTapToggle)
                val latestHoldStart by rememberUpdatedState(onMicHoldStart)
                val latestHoldRelease by rememberUpdatedState(onMicHoldRelease)

                Surface(
                    modifier = Modifier
                        .size(92.dp)
                        .testTag("hero_mic_button")
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    if (latestTriggerMode == DictationTriggerMode.HOLD_TO_TALK) {
                                        if (latestIsListening && latestIsLocked) {
                                            latestTapToggle()
                                        } else {
                                            latestHoldStart()
                                            tryAwaitRelease()
                                            latestHoldRelease()
                                        }
                                    }
                                },
                                onTap = {
                                    if (latestTriggerMode == DictationTriggerMode.TAP_TO_TOGGLE) {
                                        latestTapToggle()
                                    }
                                }
                            )
                        },
                    shape = CircleShape,
                    color = if (isListening) primaryColor else primaryGlow,
                    border = BorderStroke(
                        width = 2.dp,
                        color = if (isListening) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)
                        } else {
                            primaryColor.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = if (isListening) {
                                        listOf(primaryColor, primaryColor.copy(alpha = 0.88f))
                                    } else {
                                        listOf(primaryGlow, MaterialTheme.colorScheme.secondaryContainer)
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when (dictationState.status) {
                            DictationStatus.PREPARING,
                            DictationStatus.PROCESSING -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(30.dp),
                                    strokeWidth = 3.dp,
                                    color = if (isListening) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                            }

                            DictationStatus.LISTENING -> {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }

                            else -> {
                                Icon(
                                    painter = painterResource(R.drawable.ic_openkey_mic),
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Right Side Quick Keys: Continuous Backspace + Enter
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.width(66.dp)
            ) {
                var voiceBackspacePressed by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("voice_backspace_key")
                        .continuousBackspaceGesture(
                            onPressedChange = { voiceBackspacePressed = it },
                            onRepeatTick = onBackspace
                        ),
                    shape = RoundedCornerShape(14.dp),
                    color = if (voiceBackspacePressed) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = stringResource(R.string.cd_backspace),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                val effectiveVoiceEnterLabel = enterActionLabel?.takeUnless {
                    it.equals("Done", ignoreCase = true)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("voice_enter_key")
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onEnter),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (effectiveVoiceEnterLabel != null) {
                            Text(
                                text = effectiveVoiceEnterLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = stringResource(R.string.cd_enter),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Hint Label
        Text(
            text = when {
                dictationState.status == DictationStatus.LISTENING && dictationState.isHandsFreeLocked ->
                    stringResource(R.string.kb_locked_listening)
                dictationState.status == DictationStatus.LISTENING ->
                    stringResource(R.string.kb_listening)
                dictationState.status == DictationStatus.PROCESSING ->
                    stringResource(R.string.kb_processing)
                triggerMode == DictationTriggerMode.HOLD_TO_TALK ->
                    stringResource(R.string.kb_hold_to_speak)
                else ->
                    stringResource(R.string.kb_tap_to_speak)
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VoiceSideKey(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun VoiceSideIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AcousticWaveformBars(
    amplitude: Float,
    isActive: Boolean,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier
) {
    val barCount = 20
    val infinite = rememberInfiniteTransition(label = "wave_phase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "wave_angle"
    )

    Canvas(modifier = modifier) {
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.45f).coerceAtLeast(3f)
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val distanceFromCenter = kotlin.math.abs(i - barCount / 2f) / (barCount / 2f)
            val envelope = (1f - distanceFromCenter * 0.65f).coerceIn(0.2f, 1f)
            val dynamicWave = if (isActive) {
                0.45f + 0.55f * kotlin.math.abs(sin(phase + i * 0.55f))
            } else {
                0.22f
            }
            val barHeight = (size.height * amplitude * envelope * dynamicWave).coerceIn(4f, size.height)
            val left = i * spacing + (spacing - barWidth) / 2f
            drawRoundRect(
                color = if (isActive) activeColor.copy(alpha = 0.45f + envelope * 0.55f) else idleColor,
                topLeft = Offset(left, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun InlineHistoryPanel(
    entries: List<TranscriptionEntryEntity>,
    onPaste: (TranscriptionEntryEntity) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(222.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "QUICK PASTE · LOCAL HISTORY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Done",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Your recent on-device dictations will appear here for one-tap paste.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inline_history_item_${entry.id}")
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPaste(entry) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = entry.finalText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${entry.modelDisplayName} · ${entry.wordCount} words",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlinePolishPanel(
    dictationState: DictationUiState,
    onApplyTransform: (TextPolishTransform) -> Unit,
    onClose: () -> Unit
) {
    val transforms = remember {
        listOf(
            TextPolishTransform.PROOFREAD to "Fix grammar & voice punctuation",
            TextPolishTransform.SHORTEN to "Make concise & punchy",
            TextPolishTransform.PROFESSIONAL to "Formal email / work tone",
            TextPolishTransform.FRIENDLY to "Warm conversational tone",
            TextPolishTransform.ELABORATE to "Expand with detail"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(222.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "AI CORE POLISH · ON-DEVICE GEMINI NANO",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(
                text = "Done",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = dictationState.lastCommittedText
                    ?: "Dictate a sentence first, then tap a local AI Core style below to polish it in place.",
                style = MaterialTheme.typography.bodySmall,
                color = if (dictationState.lastCommittedText != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(transforms) { (transform, desc) ->
                val enabled = dictationState.lastCommittedText != null &&
                    dictationState.status != DictationStatus.POLISHING
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inline_polish_${transform.name.lowercase()}")
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled) { onApplyTransform(transform) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (enabled) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = transform.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = transform.label,
                            tint = if (enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimer(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
