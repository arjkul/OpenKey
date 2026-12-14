package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.DefaultKeyboardView
import com.example.data.model.DictationTriggerMode
import com.example.data.preferences.KeyboardPreferences

@Composable
fun SettingsScreen(
    preferences: KeyboardPreferences,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetTriggerMode: (DictationTriggerMode) -> Unit,
    onSetDefaultKeyboardView: (DefaultKeyboardView) -> Unit,
    onSetFloatingMicWidget: (Boolean) -> Unit,
    onSetRemoveFillerWords: (Boolean) -> Unit,
    onSetAutoProofread: (Boolean) -> Unit,
    onSetLivePartialComposing: (Boolean) -> Unit,
    onSetAutoSpace: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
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
            item {
                Text(
                    text = "Keyboard Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Appearance (Android Material You / Material Design 3)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Appearance · Material You",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Follows your Android Material 3 system theme across both Studio and the keyboard.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = preferences.themeMode == AppThemeMode.SYSTEM,
                                    onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                                    modifier = Modifier.testTag("setting_theme_system")
                                ) {
                                    Text("System", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = preferences.themeMode == AppThemeMode.LIGHT,
                                    onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                                    modifier = Modifier.testTag("setting_theme_light")
                                ) {
                                    Text("Light", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = preferences.themeMode == AppThemeMode.DARK,
                                    onClick = { onSetThemeMode(AppThemeMode.DARK) },
                                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                                    modifier = Modifier.testTag("setting_theme_dark")
                                ) {
                                    Text("Dark", maxLines = 1)
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingToggleRow(
                                title = "Dynamic Color (Material You)",
                                subtitle = "Adapt app and keyboard accents to your Android wallpaper palette.",
                                checked = preferences.dynamicColorEnabled,
                                testTag = "toggle_dynamic_color",
                                onCheckedChange = onSetDynamicColor
                            )
                        }
                    }
                }
            }

            // Dictation Trigger & Default Mode
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Voice Capture Behavior",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Choose tap-to-toggle or push-to-talk (with hands-free lock).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = preferences.triggerMode == DictationTriggerMode.TAP_TO_TOGGLE,
                                    onClick = { onSetTriggerMode(DictationTriggerMode.TAP_TO_TOGGLE) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    modifier = Modifier.testTag("setting_trigger_tap")
                                ) {
                                    Text("Tap to Toggle")
                                }
                                SegmentedButton(
                                    selected = preferences.triggerMode == DictationTriggerMode.HOLD_TO_TALK,
                                    onClick = { onSetTriggerMode(DictationTriggerMode.HOLD_TO_TALK) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    modifier = Modifier.testTag("setting_trigger_hold")
                                ) {
                                    Text("Hold to Talk")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingToggleRow(
                            title = "Floating Mic Widget (Wispr Flow Style)",
                            subtitle = "Show a compact, draggable floating mic pill instead of a full keyboard when dictating. Touches outside the pill pass straight through to the app underneath.",
                            checked = preferences.floatingMicWidgetEnabled,
                            testTag = "toggle_floating_mic_widget",
                            onCheckedChange = onSetFloatingMicWidget
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Default Keyboard Surface",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Smart Auto opens Voice Mic only for message & reply boxes, QWERTY for address/search/password bars, and Numeric Keypad for calculators & numbers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = preferences.defaultKeyboardView == DefaultKeyboardView.SMART_CONTEXT,
                                    onClick = { onSetDefaultKeyboardView(DefaultKeyboardView.SMART_CONTEXT) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                                    modifier = Modifier.testTag("setting_default_smart")
                                ) {
                                    Text("Smart Auto", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = preferences.defaultKeyboardView == DefaultKeyboardView.VOICE_FIRST,
                                    onClick = { onSetDefaultKeyboardView(DefaultKeyboardView.VOICE_FIRST) },
                                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                                    modifier = Modifier.testTag("setting_default_voice")
                                ) {
                                    Text("Voice", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = preferences.defaultKeyboardView == DefaultKeyboardView.QWERTY_FIRST,
                                    onClick = { onSetDefaultKeyboardView(DefaultKeyboardView.QWERTY_FIRST) },
                                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                                    modifier = Modifier.testTag("setting_default_qwerty")
                                ) {
                                    Text("QWERTY", maxLines = 1)
                                }
                            }
                            if (preferences.defaultKeyboardView == DefaultKeyboardView.SMART_CONTEXT) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Message & reply input boxes → Voice Mic",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Address bars, search, email & passwords → QWERTY",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Calculators, PINs, numbers & phone fields → Numeric Pad",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cleanup & AI Core Polish Toggles
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingToggleRow(
                            title = "Remove Filler Words & Stutters",
                            subtitle = "Instantly strips \"um\", \"uh\", and repeated words locally on every device.",
                            checked = preferences.removeFillerWords,
                            testTag = "toggle_filler_cleanup",
                            onCheckedChange = onSetRemoveFillerWords
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingToggleRow(
                            title = "Auto-Proofread via Google AI Core",
                            subtitle = "Automatically polish dictated text with on-device Gemini Nano when available.",
                            checked = preferences.autoProofreadWithAiCore,
                            testTag = "toggle_auto_proofread",
                            onCheckedChange = onSetAutoProofread
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingToggleRow(
                            title = "Live Partial Composing",
                            subtitle = "Stream words directly into the active text field while speaking.",
                            checked = preferences.livePartialComposing,
                            testTag = "toggle_live_partials",
                            onCheckedChange = onSetLivePartialComposing
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingToggleRow(
                            title = "Auto-Space After Dictation",
                            subtitle = "Append a trailing space so consecutive dictations flow cleanly.",
                            checked = preferences.autoSpaceAfterCommit,
                            testTag = "toggle_auto_space",
                            onCheckedChange = onSetAutoSpace
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingToggleRow(
                            title = "Tactile Key & Mic Haptics",
                            subtitle = "Subtle vibration ticks on keycap presses and voice capture.",
                            checked = preferences.hapticFeedbackEnabled,
                            testTag = "toggle_haptics",
                            onCheckedChange = onSetHapticFeedback
                        )
                    }
                }
            }

            // Privacy & Open-Source Lineage Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Local-First Privacy Architecture",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Inspired by cjpais/Handy, HandyKey runs speech recognition and text cleanup completely on your phone using Android AI Core (ML Kit GenAI) and downloadable offline Hugging Face (Sherpa-ONNX) and Vosk models. Smart context routing inspects only Android's standard EditorInfo field metadata—with zero cloud sync and zero Accessibility Service overlays.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "HandyKey · Open-Source Android IME",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
