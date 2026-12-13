package com.example.ime

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

private data class NumericKeySpec(
    val display: String,
    val commitValue: String = display,
    val isOperator: Boolean = false
)

@Composable
fun TactileNumericKeypad(
    variant: NumericKeypadVariant,
    enterActionLabel: String?,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSwitchToQwerty: () -> Unit,
    onShowImePicker: () -> Unit = {},
    onHapticTick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        when (variant) {
            NumericKeypadVariant.CALCULATOR -> CalculatorNumericRows(
                enterActionLabel = enterActionLabel,
                onCommitChar = onCommitChar,
                onBackspace = onBackspace,
                onEnter = onEnter,
                onSwitchToQwerty = onSwitchToQwerty,
                onHapticTick = onHapticTick
            )

            NumericKeypadVariant.PHONE -> PhoneNumericRows(
                enterActionLabel = enterActionLabel,
                onCommitChar = onCommitChar,
                onBackspace = onBackspace,
                onEnter = onEnter,
                onSwitchToQwerty = onSwitchToQwerty,
                onShowImePicker = onShowImePicker,
                onHapticTick = onHapticTick
            )

            NumericKeypadVariant.STANDARD -> StandardNumericRows(
                enterActionLabel = enterActionLabel,
                onCommitChar = onCommitChar,
                onBackspace = onBackspace,
                onEnter = onEnter,
                onSwitchToQwerty = onSwitchToQwerty,
                onShowImePicker = onShowImePicker,
                onHapticTick = onHapticTick
            )
        }
    }
}

@Composable
private fun CalculatorNumericRows(
    enterActionLabel: String?,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSwitchToQwerty: () -> Unit,
    onHapticTick: () -> Unit
) {
    // Row 1: 7 8 9 ÷ ⌫
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("7"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("8"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("9"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("÷", "/", isOperator = true), onCommitChar, onHapticTick)
        NumericRepeatingBackspace(onBackspace = { onHapticTick(); onBackspace() })
    }

    // Row 2: 4 5 6 × −
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("4"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("5"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("6"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("×", "*", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("−", "-", isOperator = true), onCommitChar, onHapticTick)
    }

    // Row 3: 1 2 3 + =
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("1"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("2"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("3"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("+", "+", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("=", "=", isOperator = true), onCommitChar, onHapticTick)
    }

    // Row 4: ABC 0 . % Enter
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericActionKeycap(
            label = "ABC",
            testTag = "num_key_abc",
            onClick = {
                onHapticTick()
                onSwitchToQwerty()
            }
        )
        NumericKeycap(NumericKeySpec("0"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("."), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("%", "%", isOperator = true), onCommitChar, onHapticTick)
        NumericEnterKeycap(
            label = enterActionLabel,
            onEnter = {
                onHapticTick()
                onEnter()
            }
        )
    }
}

@Composable
private fun PhoneNumericRows(
    enterActionLabel: String?,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSwitchToQwerty: () -> Unit,
    onShowImePicker: () -> Unit,
    onHapticTick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("1"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("2"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("3"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("-", "-", isOperator = true), onCommitChar, onHapticTick)
        NumericRepeatingBackspace(onBackspace = { onHapticTick(); onBackspace() })
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("4"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("5"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("6"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("(", "(", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec(")", ")", isOperator = true), onCommitChar, onHapticTick)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("7"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("8"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("9"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("*", "*", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("#", "#", isOperator = true), onCommitChar, onHapticTick)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericActionKeycap(
            label = "ABC",
            testTag = "num_key_abc",
            onClick = {
                onHapticTick()
                onSwitchToQwerty()
            }
        )
        NumericKeycap(NumericKeySpec("0"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("+", "+", isOperator = true), onCommitChar, onHapticTick)
        NumericSpaceKeycap(
            onSpace = {
                onHapticTick()
                onCommitChar(" ")
            },
            onLongPressImePicker = {
                onHapticTick()
                onShowImePicker()
            }
        )
        NumericEnterKeycap(
            label = enterActionLabel,
            onEnter = {
                onHapticTick()
                onEnter()
            }
        )
    }
}

@Composable
private fun StandardNumericRows(
    enterActionLabel: String?,
    onCommitChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSwitchToQwerty: () -> Unit,
    onShowImePicker: () -> Unit,
    onHapticTick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("1"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("2"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("3"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("-", "-", isOperator = true), onCommitChar, onHapticTick)
        NumericRepeatingBackspace(onBackspace = { onHapticTick(); onBackspace() })
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("4"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("5"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("6"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("/", "/", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec(":", ":", isOperator = true), onCommitChar, onHapticTick)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericKeycap(NumericKeySpec("7"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("8"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("9"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec(",", ",", isOperator = true), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("+", "+", isOperator = true), onCommitChar, onHapticTick)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NumericActionKeycap(
            label = "ABC",
            testTag = "num_key_abc",
            onClick = {
                onHapticTick()
                onSwitchToQwerty()
            }
        )
        NumericKeycap(NumericKeySpec("0"), onCommitChar, onHapticTick)
        NumericKeycap(NumericKeySpec("."), onCommitChar, onHapticTick)
        NumericSpaceKeycap(
            onSpace = {
                onHapticTick()
                onCommitChar(" ")
            },
            onLongPressImePicker = {
                onHapticTick()
                onShowImePicker()
            }
        )
        NumericEnterKeycap(
            label = enterActionLabel,
            onEnter = {
                onHapticTick()
                onEnter()
            }
        )
    }
}

@Composable
private fun RowScope.NumericKeycap(
    spec: NumericKeySpec,
    onCommitChar: (String) -> Unit,
    onHapticTick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val bg = when {
        pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
        spec.isOperator -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("num_key_${spec.display}")
            .pointerInput(spec.commitValue) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onHapticTick()
                        onCommitChar(spec.commitValue)
                        tryAwaitRelease()
                        pressed = false
                    }
                )
            },
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = if (spec.isOperator) {
            null
        } else {
            BorderStroke(
                width = 1.dp,
                color = if (pressed) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                }
            )
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = spec.display,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (spec.isOperator) 20.sp else 21.sp,
                    fontWeight = if (spec.isOperator) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (spec.isOperator) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun RowScope.NumericActionKeycap(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag(testTag)
            .pointerInput(label) {
                detectTapGestures(onTap = { onClick() })
            },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun RowScope.NumericSpaceKeycap(
    onSpace: () -> Unit,
    onLongPressImePicker: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("num_key_space")
            .spacebarLongPressImeGesture(
                onPressedChange = { pressed = it },
                onSpaceTap = onSpace,
                onLongPressOpenImePicker = onLongPressImePicker
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (pressed) {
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
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RowScope.NumericRepeatingBackspace(onBackspace: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("num_key_backspace")
            .continuousBackspaceGesture(
                onPressedChange = { pressed = it },
                onRepeatTick = onBackspace
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (pressed) {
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
}

@Composable
private fun RowScope.NumericEnterKeycap(
    label: String?,
    onEnter: () -> Unit
) {
    val effectiveLabel = label?.takeUnless { it.equals("Done", ignoreCase = true) }
    val latestOnEnter by rememberUpdatedState(onEnter)
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("num_key_enter")
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnEnter() })
            },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (!effectiveLabel.isNullOrBlank()) {
                Text(
                    text = effectiveLabel,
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
