package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import org.lwjgl.glfw.GLFW

enum class UiButtonVariant { PRIMARY, SECONDARY, GHOST, DANGER }

enum class UiButtonSize { SMALL, MEDIUM }

@Composable
fun Button(
    onClick: () -> Unit,
    enabled: Boolean = true,
    variant: UiButtonVariant = UiButtonVariant.SECONDARY,
    size: UiButtonSize = UiButtonSize.MEDIUM,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: UiContent,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val metrics = theme.metrics
    val base: Int
    val hover: Int
    val press: Int
    val text: Int
    var outline = 0
    when (variant) {
        UiButtonVariant.PRIMARY -> {
            base = colors.accent; hover = colors.accentHover; press = colors.accentPressed; text = colors.onAccent
        }
        UiButtonVariant.SECONDARY -> {
            base = colors.surfaceRaised; hover = colors.surfaceHover; press = colors.surfacePressed; text = colors.text
            outline = colors.border
        }
        UiButtonVariant.GHOST -> {
            base = withAlpha(colors.surfaceHover, 0); hover = colors.surfaceHover; press = colors.surfacePressed; text = colors.textMuted
        }
        UiButtonVariant.DANGER -> {
            base = colors.danger; hover = colors.dangerHover; press = colors.dangerPressed; text = colors.onAccent
        }
    }
    val height = if (size == UiButtonSize.SMALL) metrics.controlHeightSmall else metrics.controlHeight
    val padding = if (size == UiButtonSize.SMALL) metrics.paddingX * 0.7f else metrics.paddingX
    val look = Modifier
        .minSize(minHeight = height)
        .padding(padding, 0f)
        .gap(UiSpacing.XS)
        .alignItems(UiAlign.CENTER, UiAlign.CENTER)
        .foreground(text)
        .then(if (outline != 0) Modifier.border(1f, outline, UiRadius.MD) else Modifier)
        .then(theme.interactive(background = base, hover = hover, pressed = press, radius = UiRadius.MD, enabled = enabled))
        .pressed { scale(0.98f) }
        .onClick { onClick() }
        .onKeyInput { event -> activatesControl(event.key).also { if (it) onClick() } }
    Row(id = id, modifier = look then modifier, content = content)
}

@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    variant: UiButtonVariant = UiButtonVariant.SECONDARY,
    size: UiButtonSize = UiButtonSize.MEDIUM,
    icon: String? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalUiTheme.current.metrics
    Button(onClick = onClick, enabled = enabled, variant = variant, size = size, id = id, modifier = modifier) {
        if (icon != null) {
            Icon(icon, size = metrics.icon)
        }
        Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY))
    }
}

internal fun activatesControl(key: Int): Boolean =
    key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE
