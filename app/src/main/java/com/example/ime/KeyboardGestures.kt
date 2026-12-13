package com.example.ime

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Fires [onRepeatTick] immediately on press, then continuously deletes characters while the
 * finger stays down until lifted off the screen (immune to small thumb jitter/touch slop).
 */
fun Modifier.continuousBackspaceGesture(
    onPressedChange: (Boolean) -> Unit,
    onRepeatTick: () -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val latestOnPressedChange by rememberUpdatedState(onPressedChange)
    val latestOnRepeatTick by rememberUpdatedState(onRepeatTick)

    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            latestOnPressedChange(true)
            latestOnRepeatTick()

            val repeatJob = scope.launch {
                delay(320L)
                var step = 0
                while (isActive) {
                    latestOnRepeatTick()
                    val intervalMs = if (step < 8) 70L else 40L
                    step++
                    delay(intervalMs)
                }
            }

            try {
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            } finally {
                repeatJob.cancel()
                latestOnPressedChange(false)
            }
        }
    }
}

/**
 * Handles Spacebar interactions: short tap inserts a space, while holding down (~420ms)
 * opens the system keyboard switcher menu without inserting a space.
 */
fun Modifier.spacebarLongPressImeGesture(
    onPressedChange: (Boolean) -> Unit,
    onSpaceTap: () -> Unit,
    onLongPressOpenImePicker: () -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val latestOnPressedChange by rememberUpdatedState(onPressedChange)
    val latestOnSpaceTap by rememberUpdatedState(onSpaceTap)
    val latestOnLongPress by rememberUpdatedState(onLongPressOpenImePicker)

    pointerInput(Unit) {
        val maxMovePx = viewConfiguration.touchSlop * 2.5f
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val downPos = down.position
            var longPressTriggered = false
            var movedTooFar = false

            latestOnPressedChange(true)

            val longPressJob = scope.launch {
                delay(420L)
                if (!movedTooFar) {
                    longPressTriggered = true
                    latestOnLongPress()
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        change?.consume()
                        break
                    }
                    val dist = hypot(
                        change.position.x - downPos.x,
                        change.position.y - downPos.y
                    )
                    if (dist > maxMovePx) {
                        movedTooFar = true
                        longPressJob.cancel()
                    }
                    change.consume()
                }
            } finally {
                longPressJob.cancel()
                latestOnPressedChange(false)
            }

            if (!longPressTriggered && !movedTooFar) {
                latestOnSpaceTap()
            }
        }
    }
}
