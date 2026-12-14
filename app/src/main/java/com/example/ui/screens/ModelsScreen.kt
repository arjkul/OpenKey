package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DownloadedModelEntity
import com.example.data.model.SpeechEngineType
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelCatalog
import com.example.data.model.SpeechModelSpec
import com.example.speech.AiCoreCapabilityStatus
import com.example.speech.LocalDownloadState
import com.example.ui.AiCoreCapabilitiesUiState
import com.example.ui.HuggingFaceImportUiState
import java.util.Locale

@Composable
fun ModelsScreen(
    activeModelId: String,
    speechLanguageCode: String = SpeechLanguageCatalog.AUTO,
    aiCoreState: AiCoreCapabilitiesUiState,
    downloadedModels: Map<String, DownloadedModelEntity>,
    customImportedModels: List<SpeechModelSpec>,
    localDownloadStates: Map<String, LocalDownloadState>,
    hfImportState: HuggingFaceImportUiState,
    onRefreshAiCore: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectSpeechLanguage: (String) -> Unit = {},
    onDownloadAiCoreSpeech: (Boolean) -> Unit,
    onDownloadAiCoreProofreader: () -> Unit,
    onDownloadAiCoreRewriter: () -> Unit,
    onStartLocalDownload: (SpeechModelSpec) -> Unit,
    onCancelLocalDownload: (String) -> Unit,
    onDeleteLocalModel: (String) -> Unit,
    onImportHuggingFaceRepo: (String, String) -> Unit,
    onDismissHfImportStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showHfImportDialog by remember { mutableStateOf(false) }

    val huggingFaceModels = remember(customImportedModels, hfImportState.pendingSpec) {
        val curated = SpeechModelCatalog.allModels.filter {
            it.engineType == SpeechEngineType.SHERPA_ONNX
        }
        val combined = buildList {
            addAll(curated)
            customImportedModels.forEach { custom ->
                if (none { it.id == custom.id }) add(custom)
            }
            hfImportState.pendingSpec?.let { pending ->
                if (none { it.id == pending.id }) add(pending)
            }
        }
        combined
    }
    val aiCoreSpeechModels = SpeechModelCatalog.allModels.filter {
        it.engineType == SpeechEngineType.AICORE_ADVANCED || it.engineType == SpeechEngineType.AICORE_BASIC
    }
    val localVoskModels = SpeechModelCatalog.allModels.filter {
        it.engineType == SpeechEngineType.LOCAL_VOSK
    }
    val fallbackModels = SpeechModelCatalog.allModels.filter {
        it.engineType == SpeechEngineType.ANDROID_ON_DEVICE
    }
    val totalLocalMb = downloadedModels.values.sumOf { it.sizeBytes } / (1024f * 1024f)

    if (showHfImportDialog) {
        HuggingFaceImportDialog(
            isResolving = hfImportState.isResolving,
            initialLanguageCode = speechLanguageCode,
            onDismiss = { showHfImportDialog = false },
            onConfirm = { repoInput, selectedLang ->
                onImportHuggingFaceRepo(repoInput, selectedLang)
                showHfImportDialog = false
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Speech Models",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Download Dolphin (40 Indic/Asian langs), Whisper Multilingual (99 langs incl. Hindi), Cohere, Parakeet, Moonshine, SenseVoice, or Vosk locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshAiCore,
                        modifier = Modifier.testTag("refresh_aicore_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh AI Core status",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!hfImportState.errorMessage.isNullOrBlank() || !hfImportState.statusMessage.isNullOrBlank()) {
                item {
                    val isError = !hfImportState.errorMessage.isNullOrBlank()
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hfImportState.isResolving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = hfImportState.errorMessage ?: hfImportState.statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissHfImportStatus,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_clear),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!aiCoreState.statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = aiCoreState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Section 1: Hugging Face SOTA ONNX Models (Cohere Transcribe, Parakeet, Moonshine, Whisper, SenseVoice)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionHeader(
                        icon = Icons.Filled.CloudDownload,
                        title = stringResource(R.string.models_section_hf),
                        trailingText = String.format(Locale.US, "%.1f MB ON DISK", totalLocalMb),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                DictationLanguageSelectorCard(
                    selectedLanguageCode = speechLanguageCode,
                    onSelectLanguage = onSelectSpeechLanguage
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom Hugging Face Repo",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Paste any Sherpa-ONNX Hugging Face repo (Dolphin, Whisper, Cohere, Parakeet, Moonshine, SenseVoice).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showHfImportDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("import_hf_repo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddLink,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.size(5.dp))
                            Text(
                                text = stringResource(R.string.action_import_hf),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            items(huggingFaceModels, key = { it.id }) { spec ->
                val downloaded = downloadedModels[spec.id]
                val downloadState = localDownloadStates[spec.id] ?: LocalDownloadState.Idle
                LocalOfflineModelCard(
                    spec = spec,
                    downloaded = downloaded,
                    downloadState = downloadState,
                    isActive = activeModelId == spec.id,
                    onDownload = { onStartLocalDownload(spec) },
                    onCancel = { onCancelLocalDownload(spec.id) },
                    onSelect = { onSelectModel(spec.id) },
                    onDelete = { onDeleteLocalModel(spec.id) }
                )
            }

            // Section 2: Google AI Core Speech + Proofreading & Rewriting
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    icon = Icons.Filled.AutoAwesome,
                    title = stringResource(R.string.models_section_aicore),
                    trailingText = "0 MB APK"
                )
            }

            items(aiCoreSpeechModels, key = { it.id }) { spec ->
                val isAdvanced = spec.engineType == SpeechEngineType.AICORE_ADVANCED
                val status = if (isAdvanced) aiCoreState.speechAdvanced else aiCoreState.speechBasic
                val isDownloading = (if (isAdvanced) "speech_adv" else "speech_basic") in aiCoreState.downloadingKeys
                AiCoreSpeechCard(
                    spec = spec,
                    status = status,
                    isDownloading = isDownloading,
                    isActive = activeModelId == spec.id,
                    onDownload = { onDownloadAiCoreSpeech(isAdvanced) },
                    onSelect = { onSelectModel(spec.id) }
                )
            }

            // AI Core Text Polish Capabilities (Proofreader + Tone Rewriter)
            item {
                AiCorePolishCapabilityCard(
                    title = "AI Core GenAI Proofreader",
                    subtitle = "On-device Gemini Nano grammar & voice punctuation cleanup",
                    status = aiCoreState.proofreader,
                    isDownloading = "proofreader" in aiCoreState.downloadingKeys,
                    testTag = "aicore_proofreader_card",
                    onDownload = onDownloadAiCoreProofreader
                )
            }

            item {
                AiCorePolishCapabilityCard(
                    title = "AI Core GenAI Tone Rewriter",
                    subtitle = "On-device Shorten, Formal, Friendly & Expand rewrites right from the keyboard",
                    status = aiCoreState.rewriter,
                    isDownloading = "rewriter" in aiCoreState.downloadingKeys,
                    testTag = "aicore_rewriter_card",
                    onDownload = onDownloadAiCoreRewriter
                )
            }

            // Section 3: Vosk Compact Streaming Models
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    icon = Icons.Filled.Storage,
                    title = stringResource(R.string.models_section_local),
                    trailingText = "LIVE STREAMING"
                )
            }

            items(localVoskModels, key = { it.id }) { spec ->
                val downloaded = downloadedModels[spec.id]
                val downloadState = localDownloadStates[spec.id] ?: LocalDownloadState.Idle
                LocalOfflineModelCard(
                    spec = spec,
                    downloaded = downloaded,
                    downloadState = downloadState,
                    isActive = activeModelId == spec.id,
                    onDownload = { onStartLocalDownload(spec) },
                    onCancel = { onCancelLocalDownload(spec.id) },
                    onSelect = { onSelectModel(spec.id) },
                    onDelete = { onDeleteLocalModel(spec.id) }
                )
            }

            // Section 4: Native Device Fallback
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    icon = Icons.Filled.Memory,
                    title = stringResource(R.string.models_section_fallback),
                    trailingText = "BUILT-IN"
                )
            }

            items(fallbackModels, key = { it.id }) { spec ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (activeModelId == spec.id) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = spec.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ModelSelectButton(
                            isActive = activeModelId == spec.id,
                            enabled = true,
                            testTag = "select_${spec.id}",
                            onClick = { onSelectModel(spec.id) }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DictationLanguageSelectorCard(
    selectedLanguageCode: String,
    onSelectLanguage: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Dictation Language",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = SpeechLanguageCatalog.findByCode(selectedLanguageCode).displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Used by multilingual Whisper, Cohere, SenseVoice, and device fallback. Dolphin auto-detects; Vosk models are per-language.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpeechLanguageCatalog.options.forEach { option ->
                    val selected = option.code == selectedLanguageCode
                    Surface(
                        modifier = Modifier
                            .testTag("lang_chip_${option.code}")
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectLanguage(option.code) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Text(
                            text = option.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HuggingFaceImportDialog(
    isResolving: Boolean,
    initialLanguageCode: String = SpeechLanguageCatalog.AUTO,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var repoText by remember { mutableStateOf("") }
    var selectedLangCode by remember(initialLanguageCode) { mutableStateOf(initialLanguageCode) }
    val presets = listOf(
        "Dolphin 40-Lang" to "csukuangfj/sherpa-onnx-dolphin-base-ctc-multi-lang-int8-2025-04-02",
        "Whisper Base Multi" to "csukuangfj/sherpa-onnx-whisper-base",
        "Whisper Small Multi" to "csukuangfj/sherpa-onnx-whisper-small",
        "Cohere 14-Lang" to "csukuangfj2/sherpa-onnx-cohere-transcribe-14-lang-int8-2026-04-01",
        "Parakeet v2 EN" to "csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.hf_import_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter a Hugging Face repo ID or URL containing Sherpa-ONNX .onnx files and tokens.txt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = repoText,
                    onValueChange = { repoText = it },
                    placeholder = { Text(stringResource(R.string.hf_import_dialog_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hf_repo_input")
                )
                Text(
                    text = "DEFAULT LANGUAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeechLanguageCatalog.options.forEach { option ->
                        val selected = option.code == selectedLangCode
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedLangCode = option.code },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "QUICK PRESETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (label, repoId) ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { repoText = repoId },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(repoText, selectedLangCode) },
                enabled = repoText.isNotBlank() && !isResolving,
                modifier = Modifier.testTag("hf_import_confirm_button")
            ) {
                Text(stringResource(R.string.action_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailingText: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun AiCoreSpeechCard(
    spec: SpeechModelSpec,
    status: AiCoreCapabilityStatus,
    isDownloading: Boolean,
    isActive: Boolean,
    onDownload: () -> Unit,
    onSelect: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.size(8.dp))
                CapabilityStatusPill(status = status, isDownloading = isDownloading)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${spec.languageLabel} · System AI Core",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status == AiCoreCapabilityStatus.DOWNLOADABLE && !isDownloading) {
                        OutlinedButton(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("download_${spec.id}")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(stringResource(R.string.action_download))
                        }
                    }
                    ModelSelectButton(
                        isActive = isActive,
                        enabled = true,
                        testTag = "select_${spec.id}",
                        onClick = onSelect
                    )
                }
            }
        }
    }
}

@Composable
private fun AiCorePolishCapabilityCard(
    title: String,
    subtitle: String,
    status: AiCoreCapabilityStatus,
    isDownloading: Boolean,
    testTag: String,
    onDownload: () -> Unit
) {
    Surface(
        modifier = Modifier.testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoFixHigh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (status == AiCoreCapabilityStatus.DOWNLOADABLE && !isDownloading) {
                OutlinedButton(
                    onClick = onDownload,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(stringResource(R.string.action_download), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                CapabilityStatusPill(status = status, isDownloading = isDownloading)
            }
        }
    }
}

@Composable
private fun LocalOfflineModelCard(
    spec: SpeechModelSpec,
    downloaded: DownloadedModelEntity?,
    downloadState: LocalDownloadState,
    isActive: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val isReady = downloaded != null
    val isHuggingFace = spec.engineType == SpeechEngineType.SHERPA_ONNX

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!spec.huggingFaceRepo.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "huggingface.co/${spec.huggingFaceRepo}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                val sizeLabel = if (downloaded != null) {
                    String.format(Locale.US, "%.1f MB", downloaded.sizeBytes / (1024f * 1024f))
                } else {
                    "~${spec.sizeMb} MB"
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = sizeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            when (downloadState) {
                is LocalDownloadState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (downloadState.detailLabel.isNotBlank()) {
                            Text(
                                text = downloadState.detailLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Downloading %.1f / %.1f MB (%d%%)",
                                    downloadState.downloadedMb,
                                    downloadState.totalMb,
                                    (downloadState.progress * 100).toInt()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            OutlinedButton(
                                onClick = onCancel,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("cancel_${spec.id}")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                is LocalDownloadState.Extracting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = "Unpacking offline model files…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                is LocalDownloadState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Retry")
                        }
                    }
                }

                is LocalDownloadState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val badgePrefix = when {
                            isReady -> "OFFLINE READY"
                            isHuggingFace -> "SHERPA-ONNX"
                            else -> "VOSK"
                        }
                        Text(
                            text = "$badgePrefix · ${spec.languageLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isReady) {
                                IconButton(
                                    onClick = onDelete,
                                    modifier = Modifier.testTag("delete_${spec.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ModelSelectButton(
                                    isActive = isActive,
                                    enabled = true,
                                    testTag = "select_${spec.id}",
                                    onClick = onSelect
                                )
                            } else {
                                Button(
                                    onClick = onDownload,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.testTag("download_${spec.id}")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(5.dp))
                                    Text(stringResource(R.string.action_download), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityStatusPill(
    status: AiCoreCapabilityStatus,
    isDownloading: Boolean
) {
    val (label, color) = when {
        isDownloading || status == AiCoreCapabilityStatus.DOWNLOADING ->
            stringResource(R.string.status_downloading) to MaterialTheme.colorScheme.tertiary
        status == AiCoreCapabilityStatus.AVAILABLE ->
            stringResource(R.string.status_ready) to MaterialTheme.colorScheme.secondary
        status == AiCoreCapabilityStatus.DOWNLOADABLE ->
            stringResource(R.string.status_downloadable) to MaterialTheme.colorScheme.tertiary
        status == AiCoreCapabilityStatus.CHECKING ->
            "Checking…" to MaterialTheme.colorScheme.onSurfaceVariant
        else ->
            stringResource(R.string.status_unavailable) to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ModelSelectButton(
    isActive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    if (isActive) {
        Surface(
            modifier = Modifier.testTag(testTag),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.status_active),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.testTag(testTag)
        ) {
            Text(stringResource(R.string.action_use_model), style = MaterialTheme.typography.labelLarge)
        }
    }
}
