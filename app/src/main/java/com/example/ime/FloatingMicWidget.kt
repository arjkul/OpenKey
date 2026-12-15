package com.example.ime

import android.graphics.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DictationTriggerMode
import com.example.data.model.KeyboardPanelMode
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.model.TextPolishTransform
import com.example.speech.DictationStatus
import com.example.speech.DictationUiState
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Wispr Flow-inspired floating voice dictation widget rendered inside a transparent,
 * touch-through Android [android.inputmethodservice.InputMethodService] window (or inside
 * Studio's interactive preview stage).
 *
 * Only the visible floating pill, active transcript/post-commit bubble, and optional
 * quick-tools tray are reported via [onTouchableRectsChanged] so touches everywhere else
 * pass directly through to the app underneath.
 */
@Composable
fun FloatingMicOverlayStage(
    dictationState: DictationUiState,
    activeModel: SpeechModelSpec,
    speechLanguageCode: String,
    triggerMode: DictationTriggerMode,
    showNextImeKey: Boolean,
    enterActionLabel: String?,
    savedOffsetXFraction: Float,
    savedOffsetYDp: Float,
    stageHeight: Dp = 250.dp,
    onPositionCommitted: (Float, Float) -> Unit,
    onMicTapToggle: () -> Unit,
    onMicHoldStart: () -> Unit,
    onMicHoldRelease: () -> Unit,
    onLockHandsFree: () -> Unit,
    onSwitchPanel: (KeyboardPanelMode) -> Unit,
    onSwitchToDockedVoice: () -> Unit,
    onCycleModel: () -> Unit,
    onToggleTriggerMode: () -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onUndoDictation: () -> Unit,
    onRevertToRaw: () -> Unit = {},
    onApplyPolish: (TextPolishTransform) -> Unit,
    onNextIme: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onHapticTick: () -> Unit,
    onTouchableRectsChanged: (List<Rect>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var showToolsTray by remember { mutableStateOf(false) }

    val rectRegistry = remember { mutableStateMapOf<String, Rect>() }
    val latestOnRectsChanged by rememberUpdatedState(onTouchableRectsChanged)

    fun publishRect(key: String, rect: Rect) {
        val prev = rectRegistry[key]
        if (prev == null ||
            kotlin.math.abs(prev.left - rect.left) >= 2 ||
            kotlin.math.abs(prev.top - rect.top) >= 2 ||
            kotlin.math.abs(prev.right - rect.right) >= 2 ||
            kotlin.math.abs(prev.bottom - rect.bottom) >= 2
        ) {
            rectRegistry[key] = rect
            latestOnRectsChanged(rectRegistry.values.map { Rect(it) })
        }
    }

    fun clearRect(key: String) {
        if (rectRegistry.remove(key) != null) {
            latestOnRectsChanged(rectRegistry.values.map { Rect(it) })
        }
    }

    val showLivePartial = dictationState.isRecording || dictationState.partialText.isNotBlank()
    val showError = !dictationState.errorMessage.isNullOrBlank()
    val showBusy = dictationState.status == DictationStatus.PROCESSING ||
        dictationState.status == DictationStatus.POLISHING
    val showPostCommit = !showLivePartial && !showError && !showBusy && dictationState.lastCommittedLength > 0
    val showFeedbackBubble = showLivePartial || showError || showBusy || showPostCommit || !dictationState.infoNotice.isNullOrBlank()

    // Collapse tools tray automatically when listening starts so the floating chrome stays minimal
    LaunchedEffect(dictationState.isRecording) {
        if (dictationState.isRecording && showToolsTray) {
            showToolsTray = false
        }
    }

    DisposableEffect(showFeedbackBubble) {
        onDispose {
            if (!showFeedbackBubble) clearRect("feedback")
        }
    }
    DisposableEffect(showToolsTray) {
        onDispose {
            if (!showToolsTray) clearRect("tools")
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        val stageWidthPx = with(density) { maxWidth.toPx() }
        val stageHeightPx = with(density) { maxHeight.toPx() }
        val edgeMarginPx = with(density) { 12.dp.toPx() }
        val baseBottomPaddingPx = with(density) { 12.dp.toPx() }

        var pillWidthPx by remember { mutableIntStateOf(with(density) { 236.dp.toPx().roundToInt() }) }
        var pillHeightPx by remember { mutableIntStateOf(with(density) { 60.dp.toPx().roundToInt() }) }

        val maxHorizontalTravelPx = ((stageWidthPx - pillWidthPx) / 2f - edgeMarginPx).coerceAtLeast(0f)
        val maxVerticalLiftPx = (stageHeightPx - pillHeightPx - baseBottomPaddingPx - edgeMarginPx)
            .coerceIn(0f, with(density) { 148.dp.toPx() })

        var dragOffsetXPx by remember { mutableFloatStateOf(0f) }
        var dragOffsetYPx by remember { mutableFloatStateOf(0f) }
        var isDragging by remember { mutableStateOf(false) }

        LaunchedEffect(savedOffsetXFraction, savedOffsetYDp, maxHorizontalTravelPx, maxVerticalLiftPx) {
            if (!isDragging) {
                dragOffsetXPx = (savedOffsetXFraction * maxHorizontalTravelPx)
                    .coerceIn(-maxHorizontalTravelPx, maxHorizontalTravelPx)
                dragOffsetYPx = with(density) { savedOffsetYDp.dp.toPx() }
                    .coerceIn(0f, maxVerticalLiftPx)
            }
        }

        val latestCommitPos by rememberUpdatedState(onPositionCommitted)
        val onDragDelta: (Offset) -> Unit = { delta ->
            isDragging = true
            dragOffsetXPx = (dragOffsetXPx + delta.x).coerceIn(-maxHorizontalTravelPx, maxHorizontalTravelPx)
            dragOffsetYPx = (dragOffsetYPx - delta.y).coerceIn(0f, maxVerticalLiftPx)
        }
        val onDragFinished: () -> Unit = {
            isDragging = false
            val xFrac = if (maxHorizontalTravelPx > 1f) {
                (dragOffsetXPx / maxHorizontalTravelPx).coerceIn(-1f, 1f)
            } else {
                0f
            }
            val yDp = with(density) { dragOffsetYPx.toDp().value }.coerceAtLeast(0f)
            latestCommitPos(xFrac, yDp)
        }

        // Floating Feedback / Transcript / Post-Commit Bubble + Optional Tools Tray
        // Positioned cleanly above the floating pill
        val upperAnchorYPx = (baseBottomPaddingPx + dragOffsetYPx + pillHeightPx + with(density) { 10.dp.toPx() })
            .coerceAtMost((stageHeightPx - with(density) { 58.dp.toPx() }).coerceAtLeast(baseBottomPaddingPx))

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, -upperAnchorYPx.roundToInt()) }
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = showFeedbackBubble,
                enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it / 3 }),
                exit = fadeOut(tween(110)) + slideOutVertically(targetOffsetY = { it / 3 })
            ) {
                FloatingFeedbackBubble(
                    dictationState = dictationState,
                    enterActionLabel = enterActionLabel,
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
                    onEnter = {
                        onHapticTick()
                        onEnter()
                    },
                    onDismiss = onDismissBanner,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        if (b.width > 1f && b.height > 1f) {
                            publishRect(
                                "feedback",
                                Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                            )
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = showToolsTray,
                enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut(tween(110)) + slideOutVertically(targetOffsetY = { it / 2 })
            ) {
                FloatingQuickToolsTray(
                    activeModel = activeModel,
                    speechLanguageCode = speechLanguageCode,
                    triggerMode = triggerMode,
                    showNextImeKey = showNextImeKey,
                    enterActionLabel = enterActionLabel,
                    onCycleModel = {
                        onHapticTick()
                        onCycleModel()
                    },
                    onToggleTriggerMode = {
                        onHapticTick()
                        onToggleTriggerMode()
                    },
                    onBackspace = {
                        onHapticTick()
                        onBackspace()
                    },
                    onEnter = {
                        onHapticTick()
                        onEnter()
                    },
                    onOpenHistory = {
                        onHapticTick()
                        showToolsTray = false
                        onSwitchPanel(KeyboardPanelMode.HISTORY)
                    },
                    onOpenPolish = {
                        onHapticTick()
                        showToolsTray = false
                        onSwitchPanel(KeyboardPanelMode.POLISH)
                    },
                    onSwitchToDockedVoice = {
                        onHapticTick()
                        showToolsTray = false
                        onSwitchToDockedVoice()
                    },
                    onNextIme = {
                        onHapticTick()
                        showToolsTray = false
                        onNextIme()
                    },
                    onOpenSettings = {
                        onHapticTick()
                        showToolsTray = false
                        onOpenSettings()
                    },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        if (b.width > 1f && b.height > 1f) {
                            publishRect(
                                "tools",
                                Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                            )
                        }
                    }
                )
            }
        }

        // Main Draggable Wispr Flow Floating Mic Pill
        FloatingMicPill(
            dictationState = dictationState,
            activeModel = activeModel,
            speechLanguageCode = speechLanguageCode,
            triggerMode = triggerMode,
            toolsExpanded = showToolsTray,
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
            onOpenQwerty = {
                onHapticTick()
                showToolsTray = false
                onSwitchPanel(KeyboardPanelMode.QWERTY)
            },
            onShowImePicker = {
                onHapticTick()
                onShowImePicker()
            },
            onToggleTools = {
                onHapticTick()
                showToolsTray = !showToolsTray
            },
            onDragDelta = onDragDelta,
            onDragFinished = onDragFinished,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset {
                    IntOffset(
                        x = dragOffsetXPx.roundToInt(),
                        y = -(baseBottomPaddingPx + dragOffsetYPx).roundToInt()
                    )
                }
                .onGloballyPositioned { coords ->
                    pillWidthPx = coords.size.width
                    pillHeightPx = coords.size.height
                    val b = coords.boundsInWindow()
                    if (b.width > 1f && b.height > 1f) {
                        publishRect(
                            "pill",
                            Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                        )
                    }
                }
        )
    }
}

@Composable
private fun FloatingMicPill(
    dictationState: DictationUiState,
    activeModel: SpeechModelSpec,
    speechLanguageCode: String,
    triggerMode: DictationTriggerMode,
    toolsExpanded: Boolean,
    onMicTapToggle: () -> Unit,
    onMicHoldStart: () -> Unit,
    onMicHoldRelease: () -> Unit,
    onLockHandsFree: () -> Unit,
    onOpenQwerty: () -> Unit,
    onShowImePicker: () -> Unit,
    onToggleTools: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = dictationState.isRecording
    val isBusy = dictationState.status == DictationStatus.PREPARING ||
        dictationState.status == DictationStatus.PROCESSING ||
        dictationState.status == DictationStatus.POLISHING

    val animatedAmp by animateFloatAsState(
        targetValue = if (isListening) dictationState.amplitudeLevel.coerceIn(0.14f, 1f) else 0.08f,
        animationSpec = tween(85),
        label = "floating_amp"
    )
    val pulseTransition = rememberInfiniteTransition(label = "floating_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floating_pulse_alpha"
    )

    val latestTriggerMode by rememberUpdatedState(triggerMode)
    val latestIsListening by rememberUpdatedState(isListening)
    val latestIsLocked by rememberUpdatedState(dictationState.isHandsFreeLocked)
    val latestTapToggle by rememberUpdatedState(onMicTapToggle)
    val latestHoldStart by rememberUpdatedState(onMicHoldStart)
    val latestHoldRelease by rememberUpdatedState(onMicHoldRelease)
    val latestDragDelta by rememberUpdatedState(onDragDelta)
    val latestDragFinished by rememberUpdatedState(onDragFinished)

    val langShort = remember(speechLanguageCode, activeModel.id) {
        if (activeModel.isEnglishOnlyModel()) {
            "EN"
        } else {
            SpeechLanguageCatalog.findByCode(speechLanguageCode).shortLabel
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val borderColor = if (isListening) {
        primaryColor.copy(alpha = pulseAlpha)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    }

    Surface(
        modifier = modifier
            .testTag("floating_mic_pill_container")
            .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f)),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(if (isListening) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Left Drag Handle + Keyboard Switcher (Tap -> QWERTY, Long-Press -> System IME Picker)
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("floating_kb_button")
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onOpenQwerty() },
                            onLongPress = { onShowImePicker() }
                        )
                    },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = stringResource(R.string.cd_switch_qwerty),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Center Hero Wispr Flow Mic Core (Tap or Hold to dictate; drag beyond slop repositions pill)
            Surface(
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = if (isListening) 138.dp else 112.dp)
                    .testTag("floating_hero_mic_button")
                    .clip(RoundedCornerShape(24.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (latestTriggerMode == DictationTriggerMode.HOLD_TO_TALK) {
                                if (latestIsListening && latestIsLocked) {
                                    // Wait for release to stop locked hands-free session
                                    var moved = false
                                    var totalDrag = 0f
                                    val slop = viewConfiguration.touchSlop * 1.4f
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (moved) latestDragFinished() else latestTapToggle()
                                            break
                                        }
                                        val delta = change.positionChange()
                                        totalDrag += hypot(delta.x, delta.y)
                                        if (!moved && totalDrag > slop) moved = true
                                        if (moved) {
                                            change.consume()
                                            latestDragDelta(delta)
                                        }
                                    }
                                } else {
                                    latestHoldStart()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            latestHoldRelease()
                                            break
                                        }
                                    }
                                }
                            } else {
                                // TAP_TO_TOGGLE: tap toggles dictation; dragging past slop moves the floating pill
                                var isDraggingPill = false
                                var totalDrag = 0f
                                val slop = viewConfiguration.touchSlop * 1.4f
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (isDraggingPill) {
                                            latestDragFinished()
                                        } else {
                                            latestTapToggle()
                                        }
                                        break
                                    }
                                    val delta = change.positionChange()
                                    totalDrag += hypot(delta.x, delta.y)
                                    if (!isDraggingPill && totalDrag > slop) {
                                        isDraggingPill = true
                                    }
                                    if (isDraggingPill) {
                                        change.consume()
                                        latestDragDelta(delta)
                                    }
                                }
                            }
                        }
                    },
                shape = RoundedCornerShape(24.dp),
                color = if (isListening) primaryColor else MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isListening) {
                                    listOf(primaryColor, primaryColor.copy(alpha = 0.86f))
                                } else {
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                }
                            )
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isBusy -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.4.dp,
                                    color = if (isListening) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                                Text(
                                    text = if (dictationState.status == DictationStatus.POLISHING) {
                                        "Polishing"
                                    } else {
                                        "Working"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isListening) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    maxLines = 1
                                )
                            }
                        }

                        isListening -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                FloatingWaveformBars(
                                    amplitude = animatedAmp,
                                    barColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(22.dp)
                                )
                                Text(
                                    text = formatFloatingTimer(dictationState.elapsedMs),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }

                        else -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_openkey_mic),
                                    contentDescription = stringResource(R.string.cd_mic_button),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(21.dp)
                                )
                                Column(
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = if (triggerMode == DictationTriggerMode.TAP_TO_TOGGLE) {
                                            "Speak"
                                        } else {
                                            "Hold"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${activeModel.shortBadge} · $langShort",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right Action: Hands-Free Lock when listening in Hold mode, otherwise Quick Tools & Drag Handle
            if (isListening && triggerMode == DictationTriggerMode.HOLD_TO_TALK) {
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("floating_lock_button")
                        .clip(CircleShape)
                        .clickable(onClick = onLockHandsFree),
                    shape = CircleShape,
                    color = if (dictationState.isHandsFreeLocked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (dictationState.isHandsFreeLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = stringResource(R.string.kb_lock_handsfree),
                            tint = if (dictationState.isHandsFreeLocked) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("floating_tools_button")
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { latestDragFinished() },
                                onDragCancel = { latestDragFinished() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    latestDragDelta(dragAmount)
                                }
                            )
                        }
                        .clickable(onClick = onToggleTools),
                    shape = CircleShape,
                    color = if (toolsExpanded) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (toolsExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_floating_tools),
                            tint = if (toolsExpanded) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Subtle Drag Grip Indicator on the right edge (always draggable even in Hold mode)
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(44.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { latestDragFinished() },
                            onDragCancel = { latestDragFinished() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                latestDragDelta(dragAmount)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.DragIndicator,
                    contentDescription = stringResource(R.string.cd_floating_mic_drag),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingFeedbackBubble(
    dictationState: DictationUiState,
    enterActionLabel: String?,
    onUndo: () -> Unit,
    onRevertToRaw: () -> Unit,
    onQuickPolish: (TextPolishTransform) -> Unit,
    onEnter: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showLivePartial = dictationState.isRecording || dictationState.partialText.isNotBlank()
    val showError = !dictationState.errorMessage.isNullOrBlank()
    val showBusy = dictationState.status == DictationStatus.PROCESSING ||
        dictationState.status == DictationStatus.POLISHING
    val showPostCommit = !showLivePartial && !showError && !showBusy && dictationState.lastCommittedLength > 0

    Surface(
        modifier = modifier.widthIn(max = 360.dp),
        shape = RoundedCornerShape(22.dp),
        color = if (showError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(
            1.dp,
            if (showError) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            }
        )
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            when {
                showError -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = dictationState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                showLivePartial -> {
                    Row(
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
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                showBusy -> {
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
                                ?: if (dictationState.status == DictationStatus.POLISHING) {
                                    stringResource(R.string.kb_polishing)
                                } else {
                                    stringResource(R.string.kb_processing)
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                showPostCommit -> {
                    val canRevertToRaw = !dictationState.lastRawText.isNullOrBlank() &&
                        dictationState.lastRawText != dictationState.lastCommittedText
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FloatingActionChip(
                            label = stringResource(R.string.kb_undo_dictation),
                            icon = Icons.AutoMirrored.Filled.Undo,
                            accent = MaterialTheme.colorScheme.primary,
                            testTag = "floating_undo_chip",
                            onClick = onUndo
                        )
                        if (canRevertToRaw) {
                            FloatingActionChip(
                                label = stringResource(R.string.kb_use_raw),
                                icon = null,
                                accent = MaterialTheme.colorScheme.secondary,
                                testTag = "floating_raw_chip",
                                onClick = onRevertToRaw
                            )
                        }
                        FloatingActionChip(
                            label = stringResource(R.string.kb_proofread),
                            icon = Icons.Filled.AutoFixHigh,
                            accent = MaterialTheme.colorScheme.tertiary,
                            testTag = "floating_proofread_chip",
                            onClick = { onQuickPolish(TextPolishTransform.PROOFREAD) }
                        )
                        FloatingActionChip(
                            label = stringResource(R.string.kb_tone_shorten),
                            icon = null,
                            accent = MaterialTheme.colorScheme.secondary,
                            testTag = "floating_shorten_chip",
                            onClick = { onQuickPolish(TextPolishTransform.SHORTEN) }
                        )
                        val sendLabel = enterActionLabel?.takeUnless { it.equals("Done", ignoreCase = true) } ?: "Enter"
                        FloatingActionChip(
                            label = sendLabel,
                            icon = Icons.AutoMirrored.Filled.KeyboardReturn,
                            accent = MaterialTheme.colorScheme.primary,
                            testTag = "floating_enter_chip",
                            onClick = onEnter
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                else -> {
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
private fun FloatingQuickToolsTray(
    activeModel: SpeechModelSpec,
    speechLanguageCode: String,
    triggerMode: DictationTriggerMode,
    showNextImeKey: Boolean,
    enterActionLabel: String?,
    onCycleModel: () -> Unit,
    onToggleTriggerMode: () -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPolish: () -> Unit,
    onSwitchToDockedVoice: () -> Unit,
    onNextIme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val langShort = if (activeModel.isEnglishOnlyModel()) {
        "EN"
    } else {
        SpeechLanguageCatalog.findByCode(speechLanguageCode).shortLabel
    }

    Surface(
        modifier = modifier.widthIn(max = 368.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Continuous Backspace Chip
            var backspacePressed by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .testTag("floating_backspace_key")
                    .continuousBackspaceGesture(
                        onPressedChange = { backspacePressed = it },
                        onRepeatTick = onBackspace
                    ),
                shape = RoundedCornerShape(12.dp),
                color = if (backspacePressed) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = stringResource(R.string.cd_backspace),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Quick Enter / Send Chip
            val effectiveEnterLabel = enterActionLabel?.takeUnless { it.equals("Done", ignoreCase = true) }
            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .testTag("floating_tray_enter_key")
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onEnter),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = stringResource(R.string.cd_enter),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    if (effectiveEnterLabel != null) {
                        Text(
                            text = effectiveEnterLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            // Cycle Active Model
            FloatingActionChip(
                label = "${activeModel.shortBadge} · $langShort",
                icon = null,
                accent = MaterialTheme.colorScheme.primary,
                testTag = "floating_cycle_model",
                onClick = onCycleModel
            )

            // Toggle Tap / Hold mode
            FloatingActionChip(
                label = if (triggerMode == DictationTriggerMode.TAP_TO_TOGGLE) "Tap" else "Hold",
                icon = null,
                accent = MaterialTheme.colorScheme.secondary,
                testTag = "floating_trigger_toggle",
                onClick = onToggleTriggerMode
            )

            FloatingIconChip(
                icon = Icons.Filled.AutoFixHigh,
                contentDescription = stringResource(R.string.cd_open_polish),
                testTag = "floating_polish_button",
                onClick = onOpenPolish
            )

            FloatingIconChip(
                icon = Icons.Filled.History,
                contentDescription = stringResource(R.string.cd_open_history),
                testTag = "floating_history_button",
                onClick = onOpenHistory
            )

            FloatingIconChip(
                icon = Icons.Filled.ViewAgenda,
                contentDescription = stringResource(R.string.cd_dock_voice_deck),
                testTag = "floating_dock_deck_button",
                onClick = onSwitchToDockedVoice
            )

            if (showNextImeKey) {
                FloatingIconChip(
                    icon = Icons.Filled.Language,
                    contentDescription = stringResource(R.string.cd_next_keyboard),
                    testTag = "floating_next_ime_button",
                    onClick = onNextIme
                )
            }

            FloatingIconChip(
                icon = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.cd_open_settings),
                testTag = "floating_settings_button",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun FloatingActionChip(
    label: String,
    icon: ImageVector?,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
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
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FloatingIconChip(
    icon: ImageVector,
    contentDescription: String,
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
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun FloatingWaveformBars(
    amplitude: Float,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "floating_wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floating_wave_phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 9
        val spacing = size.width / (barCount * 2f)
        val barWidth = spacing.coerceAtLeast(3f)
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val distFromCenter = 1f - (kotlin.math.abs(i - barCount / 2f) / (barCount / 2f))
            val wave = ((sin(phase + i * 0.72f) + 1f) / 2f)
            val normHeight = (0.24f + amplitude * (0.42f + 0.52f * wave) * (0.55f + 0.45f * distFromCenter))
                .coerceIn(0.18f, 1f)
            val h = size.height * normHeight
            val x = spacing * 0.5f + i * (barWidth + spacing)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

private fun formatFloatingTimer(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
