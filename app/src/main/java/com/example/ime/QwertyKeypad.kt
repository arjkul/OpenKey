package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlin.math.hypot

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
    onCommitSwipedWord: (String) -> Unit,
    onReplaceLastWord: (Int, String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onToggleSymbols: () -> Unit,
    onShowImePicker: () -> Unit,
    onHapticTick: () -> Unit,
    customDictionaryWords: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    var shiftMode by remember { mutableStateOf(ShiftMode.SINGLE) }
    var secondarySymbols by remember { mutableStateOf(false) }

    // Swipe-to-type live state
    var gridRootOrigin by remember { mutableStateOf(Offset.Zero) }
    val keyRootBounds = remember { mutableStateMapOf<Char, Rect>() }
    var activeLetterKey by remember { mutableStateOf<Char?>(null) }
    var swipeTrail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var isActivelySwiping by remember { mutableStateOf(false) }
    var swipeCandidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var committedSwipeWord by remember { mutableStateOf<String?>(null) }

    val density = LocalDensity.current
    val swipeSlopPx = with(density) { 22.dp.toPx() }

    val latestShiftMode by rememberUpdatedState(shiftMode)
    val latestCustomWords by rememberUpdatedState(customDictionaryWords)
    val latestOnCommitChar by rememberUpdatedState(onCommitChar)
    val latestOnCommitSwipedWord by rememberUpdatedState(onCommitSwipedWord)
    val latestOnHapticTick by rememberUpdatedState(onHapticTick)

    fun buildLocalKeyRects(): List<SwipeKeyRect> =
        keyRootBounds.entries.map { (ch, rect) ->
            SwipeKeyRect(
                char = ch,
                left = rect.left - gridRootOrigin.x,
                top = rect.top - gridRootOrigin.y,
                right = rect.right - gridRootOrigin.x,
                bottom = rect.bottom - gridRootOrigin.y
            )
        }

    fun findLetterAt(localPos: Offset, rects: List<SwipeKeyRect>): Char? {
        rects.firstOrNull { it.contains(localPos.x, localPos.y) }?.let { return it.char }
        return null
    }

    fun findNearestLetterAt(localPos: Offset, rects: List<SwipeKeyRect>): Char? {
        findLetterAt(localPos, rects)?.let { return it }
        var best: Char? = null
        var bestDist = Float.MAX_VALUE
        for (rect in rects) {
            val d = hypot(localPos.x - rect.centerX, localPos.y - rect.centerY)
            if (d < bestDist && d <= rect.width * 1.15f) {
                bestDist = d
                best = rect.char
            }
        }
        return best
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Swipe-to-type candidate strip (appears while swiping or right after a swiped word)
        AnimatedVisibility(
            visible = !isSymbolsLayer && (isActivelySwiping || swipeCandidates.isNotEmpty()),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            SwipeSuggestionStrip(
                candidates = swipeCandidates,
                committedWord = committedSwipeWord,
                isSwiping = isActivelySwiping,
                onSelectCandidate = { replacement ->
                    val previous = committedSwipeWord
                    if (previous != null && replacement != previous) {
                        onHapticTick()
                        onReplaceLastWord(previous.length, replacement)
                        committedSwipeWord = replacement
                    }
                }
            )
        }

        if (!isSymbolsLayer) {
            // Unified swipe + tap gesture box covering the 3 QWERTY letter rows
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        gridRootOrigin = coords.positionInRoot()
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val localRects = buildLocalKeyRects()
                            val startLetter = findLetterAt(down.position, localRects)

                            // Do not intercept touches starting on Shift or Backspace
                            if (startLetter == null) return@awaitEachGesture

                            down.consume()
                            activeLetterKey = startLetter
                            val trace = ArrayList<Offset>(32).apply { add(down.position) }
                            var totalDistPx = 0f
                            var swiping = false
                            var moveTicks = 0

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (change == null || !change.pressed) {
                                        change?.consume()
                                        break
                                    }

                                    val pos = change.position
                                    val last = trace.last()
                                    val stepDist = hypot(pos.x - last.x, pos.y - last.y)

                                    if (stepDist >= 2.5f) {
                                        totalDistPx += stepDist
                                        trace.add(pos)
                                        val hovered = findNearestLetterAt(pos, localRects)
                                        activeLetterKey = hovered

                                        if (!swiping && (totalDistPx > swipeSlopPx || (hovered != null && hovered != startLetter))) {
                                            swiping = true
                                            isActivelySwiping = true
                                            committedSwipeWord = null
                                        }

                                        if (swiping) {
                                            swipeTrail = trace.toList()
                                            moveTicks++
                                            if (moveTicks % 4 == 0) {
                                                val preview = SwipeTypingDecoder.decode(
                                                    rawPoints = trace.map { SwipePoint(it.x, it.y) },
                                                    keyRects = localRects,
                                                    extraWords = latestCustomWords,
                                                    maxCandidates = 3
                                                ).map { word ->
                                                    SwipeTypingDecoder.applyShiftCasing(word, latestShiftMode)
                                                }
                                                if (preview.isNotEmpty()) {
                                                    swipeCandidates = preview
                                                }
                                            }
                                        }
                                    }
                                    change.consume()
                                }
                            } finally {
                                activeLetterKey = null
                                swipeTrail = emptyList()
                                isActivelySwiping = false
                            }

                            if (swiping) {
                                val decoded = SwipeTypingDecoder.decode(
                                    rawPoints = trace.map { SwipePoint(it.x, it.y) },
                                    keyRects = localRects,
                                    extraWords = latestCustomWords,
                                    maxCandidates = 3
                                ).map { word ->
                                    SwipeTypingDecoder.applyShiftCasing(word, latestShiftMode)
                                }

                                if (decoded.isNotEmpty()) {
                                    val chosen = decoded.first()
                                    latestOnHapticTick()
                                    latestOnCommitSwipedWord(chosen)
                                    committedSwipeWord = chosen
                                    swipeCandidates = decoded
                                    if (latestShiftMode == ShiftMode.SINGLE) {
                                        shiftMode = ShiftMode.OFF
                                    }
                                } else {
                                    swipeCandidates = emptyList()
                                    committedSwipeWord = null
                                }
                            } else {
                                // Standard single-key tap
                                swipeCandidates = emptyList()
                                committedSwipeWord = null
                                val label = if (latestShiftMode == ShiftMode.OFF) {
                                    startLetter.toString()
                                } else {
                                    startLetter.uppercase()
                                }
                                latestOnHapticTick()
                                latestOnCommitChar(label)
                                if (latestShiftMode == ShiftMode.SINGLE) {
                                    shiftMode = ShiftMode.OFF
                                }
                            }
                        }
                    }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Row 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QWERTY_ROW_1.forEach { key ->
                            val keyChar = key[0]
                            val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                            SwipeLetterKeycap(
                                label = label,
                                isPressed = activeLetterKey == keyChar,
                                onBoundsChanged = { rect -> keyRootBounds[keyChar] = rect }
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
                            val keyChar = key[0]
                            val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                            SwipeLetterKeycap(
                                label = label,
                                isPressed = activeLetterKey == keyChar,
                                onBoundsChanged = { rect -> keyRootBounds[keyChar] = rect }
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
                            val keyChar = key[0]
                            val label = if (shiftMode == ShiftMode.OFF) key else key.uppercase()
                            SwipeLetterKeycap(
                                label = label,
                                isPressed = activeLetterKey == keyChar,
                                onBoundsChanged = { rect -> keyRootBounds[keyChar] = rect }
                            )
                        }
                        RepeatingBackspaceKeycap(
                            weight = 1.45f,
                            onBackspace = {
                                swipeCandidates = emptyList()
                                committedSwipeWord = null
                                onHapticTick()
                                onBackspace()
                            }
                        )
                    }
                }

                // Material 3 Glowing Tapered Swipe Trail Overlay
                if (swipeTrail.size >= 2) {
                    val primaryColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val maxPoints = 36
                        val tail = if (swipeTrail.size > maxPoints) {
                            swipeTrail.subList(swipeTrail.size - maxPoints, swipeTrail.size)
                        } else {
                            swipeTrail
                        }
                        val total = (tail.size - 1).coerceAtLeast(1)
                        for (i in 1 until tail.size) {
                            val progress = i.toFloat() / total.toFloat()
                            val coreWidth = (2.dp.toPx() + progress * 5.dp.toPx())
                            val glowWidth = coreWidth * 2.1f
                            // Soft outer glow
                            drawLine(
                                color = primaryColor.copy(alpha = 0.22f * progress),
                                start = tail[i - 1],
                                end = tail[i],
                                strokeWidth = glowWidth,
                                cap = StrokeCap.Round
                            )
                            // Crisp inner ribbon
                            drawLine(
                                color = primaryColor.copy(alpha = 0.35f + 0.55f * progress),
                                start = tail[i - 1],
                                end = tail[i],
                                strokeWidth = coreWidth,
                                cap = StrokeCap.Round
                            )
                        }
                        val tip = tail.last()
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.28f),
                            radius = 12.dp.toPx(),
                            center = tip
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = 5.dp.toPx(),
                            center = tip
                        )
                    }
                }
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

        // Row 4: ?123/ABC, Comma, Spacebar (long-press switches keyboards), Period, Enter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ActionTextKeycap(
                label = if (isSymbolsLayer) "ABC" else "?123",
                weight = 1.45f,
                testTag = "key_symbols_toggle",
                onClick = {
                    swipeCandidates = emptyList()
                    committedSwipeWord = null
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
                    swipeCandidates = emptyList()
                    committedSwipeWord = null
                    onHapticTick()
                    onCommitChar(",")
                }
            )
            // Spacebar: tap for space, long-press to open system keyboard switcher menu
            var spacePressed by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .weight(4.1f)
                    .height(45.dp)
                    .testTag("key_space")
                    .spacebarLongPressImeGesture(
                        onPressedChange = { spacePressed = it },
                        onSpaceTap = {
                            swipeCandidates = emptyList()
                            committedSwipeWord = null
                            onHapticTick()
                            onCommitChar(" ")
                        },
                        onLongPressOpenImePicker = {
                            onHapticTick()
                            onShowImePicker()
                        }
                    ),
                shape = RoundedCornerShape(10.dp),
                color = if (spacePressed) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (spacePressed) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    }
                )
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ActionTextKeycap(
                label = ".",
                weight = 0.85f,
                testTag = "key_period",
                onClick = {
                    swipeCandidates = emptyList()
                    committedSwipeWord = null
                    onHapticTick()
                    onCommitChar(".")
                }
            )
            // Enter / IME Action Key (always shows Enter icon instead of "Done")
            val effectiveEnterLabel = enterActionLabel?.takeUnless {
                it.equals("Done", ignoreCase = true)
            }
            val latestOnEnter by rememberUpdatedState(onEnter)
            Surface(
                modifier = Modifier
                    .weight(1.65f)
                    .height(45.dp)
                    .testTag("key_enter")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                swipeCandidates = emptyList()
                                committedSwipeWord = null
                                latestOnHapticTick()
                                latestOnEnter()
                            }
                        )
                    },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (effectiveEnterLabel != null) {
                        Text(
                            text = effectiveEnterLabel,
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
private fun SwipeSuggestionStrip(
    candidates: List<String>,
    committedWord: String?,
    isSwiping: Boolean,
    onSelectCandidate: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Gesture,
            contentDescription = stringResource(R.string.cd_swipe_suggestions),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        if (candidates.isEmpty() && isSwiping) {
            Text(
                text = stringResource(R.string.kb_swipe_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            candidates.forEachIndexed { index, word ->
                val isSelected = if (committedWord != null) {
                    word == committedWord
                } else {
                    index == 0
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .testTag("swipe_candidate_$index")
                        .clip(RoundedCornerShape(13.dp))
                        .clickable(enabled = !isSwiping) { onSelectCandidate(word) },
                    shape = RoundedCornerShape(13.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    border = if (isSelected) {
                        null
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = word,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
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
private fun RowScope.SwipeLetterKeycap(
    label: String,
    isPressed: Boolean,
    onBoundsChanged: (Rect) -> Unit
) {
    val bg = if (isPressed) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(45.dp)
            .testTag("key_$label")
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            },
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPressed) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = if (isPressed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun RowScope.CharacterKeycap(
    label: String,
    onPress: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnPress by rememberUpdatedState(onPress)
    val bg = if (pressed) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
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
                        latestOnPress()
                        tryAwaitRelease()
                        pressed = false
                    }
                )
            },
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = BorderStroke(
            width = 1.dp,
            color = if (pressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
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
    val latestOnClick by rememberUpdatedState(onClick)
    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag(testTag)
            .pointerInput(label) {
                detectTapGestures(onTap = { latestOnClick() })
            },
        shape = RoundedCornerShape(10.dp),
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
private fun RowScope.ActionIconKeycap(
    icon: ImageVector,
    contentDescription: String,
    isHighlighted: Boolean,
    weight: Float,
    testTag: String,
    onClick: () -> Unit
) {
    val latestOnClick by rememberUpdatedState(onClick)
    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag(testTag)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { latestOnClick() })
            },
        shape = RoundedCornerShape(10.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isHighlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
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
    var pressed by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .weight(weight)
            .height(45.dp)
            .testTag("key_backspace")
            .continuousBackspaceGesture(
                onPressedChange = { pressed = it },
                onRepeatTick = onBackspace
            ),
        shape = RoundedCornerShape(10.dp),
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
