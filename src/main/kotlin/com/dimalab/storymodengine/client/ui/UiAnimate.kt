package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import kotlinx.coroutines.isActive

@Composable
fun animateFloatAsState(target: Float, durationMillis: Long = 180L, easing: UiEasing = UiEasing.EASE_OUT): State<Float> {
    val state = remember { mutableStateOf(target) }
    LaunchedEffect(target, durationMillis) {
        val from = state.value
        if (durationMillis <= 0L || from == target) {
            state.value = target
            return@LaunchedEffect
        }
        val durationNanos = durationMillis * 1_000_000L
        var startNanos = -1L
        while (isActive) {
            val now = withFrameNanos { it }
            if (startNanos < 0L) {
                startNanos = now
            }
            val linear = ((now - startNanos).toFloat() / durationNanos).coerceIn(0f, 1f)
            state.value = from + (target - from) * easing.transform(linear)
            if (linear >= 1f) {
                break
            }
        }
    }
    return state
}

private class PlacedFlag {
    var value = false
}

@Composable
fun AnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    durationMillis: Long = 180L,
    easing: UiEasing = UiEasing.EASE_IN_OUT,
    slideY: Float = 0f,
    scaleFrom: Float = 1f,
    content: UiContent,
) {
    var present by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val placedHidden = remember { PlacedFlag() }

    LaunchedEffect(visible) {
        if (visible) {
            placedHidden.value = false
            present = true
            while (isActive && !placedHidden.value) {
                withFrameNanos { }
            }
            shown = true
        } else {
            shown = false
            val startNanos = withFrameNanos { it }
            val durationNanos = durationMillis * 1_000_000L
            while (isActive && withFrameNanos { it } - startNanos < durationNanos) {
            }
            present = false
        }
    }

    if (!present) {
        return
    }

    var animated = modifier.opacity(if (shown) 1f else 0f)
    if (slideY != 0f) {
        animated = animated.translate(0f, if (shown) 0f else slideY)
    }
    if (scaleFrom != 1f) {
        animated = animated.scale(if (shown) 1f else scaleFrom)
    }
    animated = animated
        .transition("all", durationMillis, easing)
        .onPlaced { if (!shown) placedHidden.value = true }
    Box(modifier = animated, content = content)
}
