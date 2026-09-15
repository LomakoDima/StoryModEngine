package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.lwjgl.glfw.GLFW
import kotlin.math.max
import kotlin.math.round

/**
 * A value between [min] and [max], snapped to [step] when it is above zero. A press jumps to the pointer and dragging
 * follows it anywhere, reporting through [onValueChange]; [onValueCommit] fires once the press is let go. With focus,
 * the arrow keys move a step (1% without one), Page Up/Down 10%, Home/End to the ends.
 */
@Composable
fun Slider(
    value: Float = 0f,
    min: Float = 0f,
    max: Float = 1f,
    step: Float = 0f,
    onValueChange: ((Float) -> Unit)? = null,
    onValueCommit: ((Float) -> Unit)? = null,
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val range = max - min
    val fraction = if (range == 0f) 0f else ((value - min) / range).coerceIn(0f, 1f)
    var width by remember { mutableStateOf(0f) }

    fun snap(raw: Float): Float {
        val stepped = if (step > 0f) min + round((raw - min) / step) * step else raw
        return stepped.coerceIn(minOf(min, max), maxOf(min, max))
    }

    fun report(next: Float) {
        if (next != value) {
            onValueChange?.invoke(next)
        }
    }

    // The thumb's centre travels between half a thumb from each end, so the value under the pointer is where the thumb is.
    fun valueAt(localX: Float, boxWidth: Float): Float {
        val usable = (boxWidth - THUMB).coerceAtLeast(1f)
        return snap(min + range * ((localX - THUMB / 2f) / usable).coerceIn(0f, 1f))
    }

    val keyStep = if (step > 0f) step else range / 100f
    val look = Modifier
        .size(UiLength.Px(120f), UiLength.Px(THUMB))
        .borderRadius(THUMB / 2f)
        .cursor(UiCursorShape.POINTER)
        .focusable()
        .then(theme.focusRing(THUMB / 2f))
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onPlaced { if (it.width != width) width = it.width }
        .onPress { report(valueAt(it.localX, it.width)) }
        .onDrag { report(valueAt(it.localX, it.width)) }
        .onRelease { onValueCommit?.invoke(value) }
        .onKeyInput { event ->
            val next = when (event.key) {
                GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP -> value + keyStep
                GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_DOWN -> value - keyStep
                GLFW.GLFW_KEY_PAGE_UP -> value + range * 0.1f
                GLFW.GLFW_KEY_PAGE_DOWN -> value - range * 0.1f
                GLFW.GLFW_KEY_HOME -> min
                GLFW.GLFW_KEY_END -> max
                else -> null
            }
            if (next == null) {
                false
            } else {
                val snapped = snap(next)
                report(snapped)
                onValueCommit?.invoke(snapped)
                true
            }
        }

    Box(id = id, modifier = look then modifier) {
        val thumbX = (width - THUMB).coerceAtLeast(0f) * fraction
        Box(
            modifier = Modifier
                .size(UiLength.Fill, UiLength.Px(TRACK))
                .align(UiAlign.START, UiAlign.CENTER)
                .borderRadius(TRACK / 2f)
                .background(colors.track),
        )
        Box(
            modifier = Modifier
                .size(UiLength.Px(max(TRACK, thumbX + THUMB / 2f)), UiLength.Px(TRACK))
                .align(UiAlign.START, UiAlign.CENTER)
                .borderRadius(TRACK / 2f)
                .background(colors.accent),
        )
        Box(
            modifier = Modifier
                .size(UiLength.Px(THUMB), UiLength.Px(THUMB))
                .align(UiAlign.START, UiAlign.CENTER)
                .position(thumbX, 0f)
                .borderRadius(THUMB / 2f)
                .background(colors.onAccent)
                .border(1f, withAlpha(0xFF000000.toInt(), 0x50), THUMB / 2f)
                .then(theme.transitions("transform"))
                .hovered { scale(1.15f) },
        )
    }
}

private const val THUMB = 12f
private const val TRACK = 4f
