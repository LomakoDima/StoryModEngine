package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import org.lwjgl.glfw.GLFW

/**
 * A checkbox, or a switch with [variant] `SWITCH`, with an optional [label] that is clickable too. Clicking it, or Space
 * or Enter while focused, reports the opposite of [checked] through [onCheckedChange]; it shows whatever [checked] says.
 */
@Composable
fun Checkbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    label: String? = null,
    variant: UiCheckboxVariant = UiCheckboxVariant.CHECKBOX,
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val progress by animateFloatAsState(if (checked) 1f else 0f, durationMillis = TOGGLE_MILLIS)
    val toggle: () -> Unit = { onCheckedChange?.invoke(if (variant == UiCheckboxVariant.RADIO) true else !checked) }
    ToggleRow(id, label, enabled, focusable = true, onActivate = toggle, modifier = modifier) {
        when (variant) {
            UiCheckboxVariant.SWITCH -> SwitchMark(progress, colors)
            UiCheckboxVariant.RADIO -> RadioMark(progress, colors)
            UiCheckboxVariant.CHECKBOX -> CheckMark(progress, colors)
        }
    }
}

/** One radio button; [onClick] is expected to select it. For a set of them, see [RadioGroup]. */
@Composable
fun RadioButton(
    selected: Boolean,
    onClick: () -> Unit,
    label: String? = null,
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalUiTheme.current.colors
    val progress by animateFloatAsState(if (selected) 1f else 0f, durationMillis = TOGGLE_MILLIS)
    ToggleRow(id, label, enabled, focusable = true, onActivate = onClick, modifier = modifier) {
        RadioMark(progress, colors)
    }
}

/**
 * One choice out of [options], shown as radio buttons. The group takes focus as a whole — its ring goes around all of
 * them — and the arrow keys move the selection, wrapping around.
 */
@Composable
fun <T> RadioGroup(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: (T) -> String = { it.toString() },
    horizontal: Boolean = false,
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val look = Modifier
        .gap(if (horizontal) 10f else 3f)
        .padding(2f)
        .borderRadius(theme.radius)
        .focusable()
        .then(theme.focusRing())
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onKeyInput { event ->
            val delta = when (event.key) {
                GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_RIGHT -> 1
                GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_LEFT -> -1
                else -> 0
            }
            if (delta == 0 || options.isEmpty()) {
                false
            } else {
                val current = options.indexOf(selected)
                val next = if (current < 0) {
                    if (delta > 0) 0 else options.lastIndex
                } else {
                    (current + delta + options.size) % options.size
                }
                onSelect(options[next])
                true
            }
        }
    val content: UiContent = {
        for (option in options) {
            val progress by animateFloatAsState(if (option == selected) 1f else 0f, durationMillis = TOGGLE_MILLIS)
            ToggleRow(null, label(option), enabled, focusable = false, onActivate = { onSelect(option) }, modifier = Modifier) {
                RadioMark(progress, theme.colors)
            }
        }
    }
    if (horizontal) {
        Row(id = id, modifier = look.alignItems(UiAlign.START, UiAlign.CENTER) then modifier, content = content)
    } else {
        Column(id = id, modifier = look then modifier, content = content)
    }
}

/** The clickable row every toggle shares: its mark, then its label. */
@Composable
private fun ToggleRow(
    id: String?,
    label: String?,
    enabled: Boolean,
    focusable: Boolean,
    onActivate: () -> Unit,
    modifier: Modifier,
    mark: UiContent,
) {
    val theme = LocalUiTheme.current
    var look = Modifier
        .gap(5f)
        .padding(2f)
        .alignItems(UiAlign.START, UiAlign.CENTER)
        .borderRadius(theme.radius)
        .foreground(theme.colors.text)
        .cursor(UiCursorShape.POINTER)
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onClick { onActivate() }
    if (focusable) {
        look = look
            .focusable()
            .then(theme.focusRing())
            .onKeyInput { event -> activatesControl(event.key).also { if (it) onActivate() } }
    }
    Row(id = id, modifier = look then modifier) {
        mark()
        if (label != null) {
            Text(label, modifier = Modifier.textWrap(false))
        }
    }
}

/** A tick drawn as two rotated bars — the font's own check glyph cannot be relied on. */
@Composable
private fun CheckMark(progress: Float, colors: UiThemeColors) {
    Box(
        modifier = Modifier
            .size(UiLength.Px(12f), UiLength.Px(12f))
            .background(lerpColor(colors.surface, colors.accent, progress))
            .border(1f, lerpColor(colors.border, colors.accent, progress), 3f),
    ) {
        val bar = Modifier.background(colors.onAccent).opacity(progress).borderRadius(0.9f)
        Box(modifier = bar.size(UiLength.Px(1.8f), UiLength.Px(4.5f)).position(2.85f, 5f).rotate(-45f))
        Box(modifier = bar.size(UiLength.Px(1.8f), UiLength.Px(8.1f)).position(6.35f, 1.7f).rotate(39.3f))
    }
}

@Composable
private fun RadioMark(progress: Float, colors: UiThemeColors) {
    Box(
        modifier = Modifier
            .size(UiLength.Px(12f), UiLength.Px(12f))
            .background(colors.surface)
            .border(1f, lerpColor(colors.border, colors.accent, progress), 6f),
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(6f), UiLength.Px(6f))
                .position(3f, 3f)
                .borderRadius(3f)
                .background(colors.accent)
                .scale(progress),
        )
    }
}

@Composable
private fun SwitchMark(progress: Float, colors: UiThemeColors) {
    Box(
        modifier = Modifier
            .size(UiLength.Px(24f), UiLength.Px(14f))
            .borderRadius(7f)
            .background(lerpColor(colors.track, colors.accent, progress)),
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(10f), UiLength.Px(10f))
                .position(2f + 10f * progress, 2f)
                .borderRadius(5f)
                .background(colors.onAccent),
        )
    }
}

private const val TOGGLE_MILLIS = 120L
