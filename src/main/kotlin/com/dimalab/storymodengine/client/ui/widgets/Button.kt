package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import org.lwjgl.glfw.GLFW

enum class UiButtonVariant { PRIMARY, SECONDARY, GHOST, DANGER }

/**
 * A button with any [content] — text, an icon, both. Clicking it, or Enter or Space while it has focus, calls [onClick].
 * [variant] picks the theme's colours; the caller's [modifier] overrides any of the look.
 */
@Composable
fun Button(
    onClick: () -> Unit,
    enabled: Boolean = true,
    variant: UiButtonVariant = UiButtonVariant.SECONDARY,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val base: Int
    val hover: Int
    val press: Int
    val text: Int
    when (variant) {
        UiButtonVariant.PRIMARY -> {
            base = colors.accent; hover = colors.accentHover; press = colors.accentPressed; text = colors.onAccent
        }
        UiButtonVariant.SECONDARY -> {
            base = colors.surfaceRaised; hover = colors.surfaceHover; press = colors.surfacePressed; text = colors.text
        }
        UiButtonVariant.GHOST -> {
            base = withAlpha(colors.surfaceHover, 0); hover = colors.surfaceHover; press = colors.surfacePressed; text = colors.text
        }
        UiButtonVariant.DANGER -> {
            base = colors.danger; hover = colors.dangerHover; press = colors.dangerPressed; text = colors.onAccent
        }
    }
    val look = Modifier
        .padding(10f, 5f)
        .gap(4f)
        .alignItems(UiAlign.START, UiAlign.CENTER)
        .background(base)
        .borderRadius(theme.radius)
        .foreground(text)
        .cursor(UiCursorShape.POINTER)
        .focusable()
        .then(theme.transitions("background", "border", "transform"))
        .hovered { background(hover) }
        .pressed { background(press).scale(0.97f) }
        .then(theme.focusRing())
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onClick { onClick() }
        .onKeyInput { event -> activatesControl(event.key).also { if (it) onClick() } }
    Row(id = id, modifier = look then modifier, content = content)
}

/** A button labelled with [text]. */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    variant: UiButtonVariant = UiButtonVariant.SECONDARY,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    Button(onClick = onClick, enabled = enabled, variant = variant, id = id, modifier = modifier) {
        Text(text, modifier = Modifier.textWrap(false))
    }
}

/** Enter, keypad Enter or Space — the keys that press a focused button or toggle. */
internal fun activatesControl(key: Int): Boolean =
    key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE
