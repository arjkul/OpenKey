package com.example.ime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ShiftMode { OFF, SINGLE, CAPS_LOCK }

private val QWERTY_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QWERTY_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QWERTY_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

private val NUM_ROW_1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val SYM_ROW_2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
private val SYM_ROW_3 = listOf("*", "\"", "'", ":", ";", "!", "?")

private val ALT_ROW_1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "{", "}")
private val ALT_ROW_2 = listOf("£", "¢", "€", "¥", "^", "°", "=", "[", "]", "\\")
private val ALT_ROW_3 = listOf("%", "©", "®", "™", "✓", "<", ">")

@Composable
fun TactileQwertyKeypad(
    isSymbolsLayer: Boolean,
    activeModelBadge: String,
    enterActionLabel: String?,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onToggleSymbols: () -> Unit,
    onHapticTick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var shiftMode by remember { mutableStateOf(ShiftMode.SINGLE) }
    var secondarySymbols by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (!isSymbolsLayer) {
            // Row 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QWERTY_ROW_1.forEach { key ->
                    val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                    CharacterKeycap(
                        label = label,
                        onPress = {
                            onHapticTick()
                            onCommitChar(label)
                            if (shiftMode == ShiftMode.SINGLE) shiftMode = ShiftMode.OFF
                        }
                    )
                }
            }

            // Row 2
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QWERTY_ROW_2.forEach { key ->
                    val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                    CharacterKeycap(
                        label = label,
                        onPress = {
                            onHapticTick()
                            onCommitChar(label)
                            if (shiftMode == ShiftMode.SINGLE) shiftMode = ShiftMode.OFF
                        }
                    )
                }
            }

            // Row 3 (Shift + Letters + Backspace)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ActionIconKeycap(
                    icon = if (shiftMode == ShiftMode.CAPS_LOCK) {
                        Icons.Filled.KeyboardCapslock
                    } else {
                        Icons.Filled.KeyboardDoubleArrowUp
                    },
                    contentDescription = stringResource(R.string.cd_shift),
                    isHighlighted = shiftMode != ShiftMode.OFF,
                    weight = 1.45f,
                    testTag = "key_shift",
                    onClick = {
                        onHapticTick()
                        shiftMode = when (shiftMode) {
                            ShiftMode.OFF -> ShiftMode.SINGLE
                            ShiftMode.SINGLE -> ShiftMode.CAPS_LOCK
                            ShiftMode.CAPS_LOCK -> ShiftMode.OFF
                        }
                    }
                )
                QWERTY_ROW_3.forEach { key ->
                    val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                    CharacterKeycap(
                        label = label,
                        onPress = {
                            onHapticTick()
                            onCommitChar(label)
                            if (shiftMode == ShiftMode.SINGLE) shiftMode = ShiftMode.OFF
                        }
                    )
                }
                RepeatingBackspaceKeycap(
                    weight = 1.45f,
                    onBackspace = {
                        onHapticTick()
                        onBackspace()
                    }
                )
            }
        } else {
            val row1 = if (secondarySymbols) ALT_ROW_1 else NUM_ROW_1
            val row2 = if (secondarySymbols) ALT_ROW_2 else SYM_ROW_2
            val row3 = if (secondarySymbols) ALT_ROW_3 else SYM_ROW_3

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row1.forEach { sym ->
                    CharacterKeycap(
                        label = sym,
                        onPress = {
                            onHapticTick()
                            onCommitChar(sym)
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row2.forEach { sym ->
                    CharacterKeycap(
                        label = sym,
                        onPress = {
                            onHapticTick()
                            onCommitChar(sym)
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ActionTextKeycap(
                    label = if (secondarySymbols) "123" else "=\\<",
                    weight = 1.45f,
                    testTag = "key_alt_symbols",
                    onClick = {
                        onHapticTick()
                        secondarySymbols = !secondarySymbols
                    }
                )
                row3.forEach { sym ->
                    CharacterKeycap(
                        label = sym,
                        onPress = {
                            onHapticTick()
                            onCommitChar(sym)
                        }
                    )
                }
                RepeatingBackspaceKeycap(
                    weight = 1.45f,
                    onBackspace = {
                        onHapticTick()
                        onBackspace()
                    }
                )
            }
        }

        // Row 4: ?123/ABC, Comma, Spacebar, Period, Enter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ActionTextKeycap(
                label = if (isSymbolsLayer) "ABC" else "?123",
                weight = 1.45f,
                testTag = "key_symbols_toggle",
                onClick = {
                    onHapticTick()
                    secondarySymbols = false
                    onToggleSymbols()
                }
            )
            ActionTextKeycap(
                label = ",",
                weight = 0.85f,
                testTag = "key_comma",
                onClick = {
                    onHapticTick()
                    onCommitChar(",")
                }
            )
            // Spacebar
            Surface(
                modifier = Modifier
                    .weight(4.1f)
                    .height(45.dp)
                    .testTag("key_space")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                onHapticTick()
                                onCommitChar(" ")
                            }
                        )
                    },
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SpaceBar,
                        contentDescription = stringResource(R.string.cd_space),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "  $activeModelBadge",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ActionTextKeycap(
                label = ".",
                weight = 0.85f,
                testTag = "key_period",
                onClick = {
                    onHapticTick()
                    onCommitChar(".")
                }
            )
            // Enter / IME Action Key (Warm Coral accent)
            Surface(
                modifier = Modifier
                    .weight(1.65f)
                    .height(45.dp)
                    .testTag("key_enter")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                onHapticTick()
                                onEnter()
                            }
                        )
                    },
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (enterActionLabel != null) {
                        Text(
                            text = enterActionLabel,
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
}

@Composable
private fun RowScope.CharacterKeycap(
    label: String,
    onPress: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val bg = if (pressed) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(45.dp)
            .testTag("key_$label")
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onPress()
                        tryAwaitRelease()
                        pressed = false
                    }
                )
            },
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = if (pressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RowScope.ActionTextKeycap(
    label: String,
    weight: Float,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag(testTag)
            .pointerInput(label) {
                detectTapGestures(onTap = { onClick() })
            },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RowScope.ActionIconKeycap(
    icon: ImageVector,
    contentDescription: String,
    isHighlighted: Boolean,
    weight: Float,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag(testTag)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            },
        shape = RoundedCornerShape(8.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isHighlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isHighlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RowScope.RepeatingBackspaceKeycap(
    weight: Float,
    onBackspace: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag("key_backspace")
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onBackspace()
                        val repeatJob = scope.launch {
                            delay(360L)
                            while (true) {
                                onBackspace()
                                delay(65L)
                            }
                        }
                        tryAwaitRelease()
                        repeatJob.cancel()
                        pressed = false
                    }
                )
            },
        shape = RoundedCornerShape(8.dp),
        color = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = stringResource(R.string.cd_backspace),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
