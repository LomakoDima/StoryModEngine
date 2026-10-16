package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.minecraft.client.gui.screens.Screen
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

@Composable
fun NumberField(
    value: Double,
    onValueChange: (Double) -> Unit,
    min: Double = Double.NEGATIVE_INFINITY,
    max: Double = Double.POSITIVE_INFINITY,
    step: Double = 1.0,
    decimals: Int = 0,
    enabled: Boolean = true,
    steppers: Boolean = false,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }

    fun format(number: Double): String =
        if (decimals <= 0) number.roundToLong().toString() else String.format(Locale.ROOT, "%.${decimals}f", number)

    fun clean(number: Double): Double {
        val factor = 10.0.pow(decimals.coerceAtLeast(0))
        return Math.round(number.coerceIn(min, max) * factor) / factor
    }

    fun commit() {
        val next = clean(UiNumbers.parse(buffer) ?: value)
        if (next != value) {
            onValueChange(next)
        }
        buffer = format(next)
    }

    fun bump(direction: Int) {
        if (!enabled) {
            return
        }
        val amount = step * (if (Screen.hasShiftDown()) 10 else 1)
        val next = clean(value + direction * amount)
        if (next != value) {
            onValueChange(next)
        }
        buffer = format(next)
    }

    val defaultWidth = if (steppers) 96f else 64f
    Row(id = id, modifier = Modifier.width(UiLength.Px(defaultWidth)).gap(2f).alignItems(UiAlign.START, UiAlign.CENTER) then modifier) {
        TextField(
            value = if (editing) buffer else format(value),
            onValueChange = { typed ->
                buffer = typed
                UiNumbers.parse(typed)?.let { parsed ->
                    if (parsed in min..max) {
                        onValueChange(parsed)
                    }
                }
            },
            enabled = enabled,
            filter = if (decimals > 0) UiTextFilter.DECIMAL else UiTextFilter.INTEGER,
            onSubmit = { commit() },
            scrub = UiScrub(
                value = { value },
                perPixel = UiScrub.perPixelFor(decimals, min, max, step),
                min = min,
                max = max,
                decimals = decimals.coerceAtLeast(0),
                onScrub = { next ->
                    buffer = format(next)
                    onValueChange(next)
                },
            ),
            onFocusChange = { focused ->
                if (focused) {
                    buffer = format(value)
                    editing = true
                } else {
                    commit()
                    editing = false
                }
            },
            modifier = Modifier
                .width(UiLength.Px(16f))
                .grow(1f)
                .onKeyInput { event ->
                    when (event.key) {
                        GLFW.GLFW_KEY_UP -> {
                            bump(1)
                            true
                        }
                        GLFW.GLFW_KEY_DOWN -> {
                            bump(-1)
                            true
                        }
                        else -> false
                    }
                }
                .onWheel { event ->
                    if (!enabled || event.scrollAmount == 0f) {
                        false
                    } else {
                        bump(if (event.scrollAmount > 0f) 1 else -1)
                        true
                    }
                },
        )
        if (steppers) {
            StepButton("-", enabled) { bump(-1) }
            StepButton("+", enabled) { bump(1) }
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(14f), UiLength.Px(14f))
            .borderRadius(3f)
            .background(colors.surfaceRaised)
            .foreground(colors.text)
            .cursor(UiCursorShape.POINTER)
            .then(theme.transitions("background"))
            .hovered { background(colors.surfaceHover) }
            .pressed { background(colors.surfacePressed) }
            .then(theme.disabledLook())
            .disabled(!enabled)
            .onClick { onClick() },
    ) {
        Text(label, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).textWrap(false))
    }
}
