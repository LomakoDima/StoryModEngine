package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

enum class UiSwitchSize(val track: Float, val height: Float, val knob: Float, val inset: Float) {
    SMALL(20f, 11f, 7f, 2f),
    MEDIUM(26f, 14f, 10f, 2f),
    LARGE(34f, 18f, 13f, 2.5f),
}

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    label: String? = null,
    description: String? = null,
    size: UiSwitchSize = UiSwitchSize.MEDIUM,
    enabled: Boolean = true,
    labelFirst: Boolean = false,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val progress by animateFloatAsState(if (checked) 1f else 0f, durationMillis = SWITCH_MILLIS)
    val toggle: () -> Unit = { if (enabled) onCheckedChange?.invoke(!checked) }
    val interactive = enabled && onCheckedChange != null
    val row = Modifier
        .gap(UiSpacing.SM)
        .padding(UiSpacing.XXS)
        .alignItems(UiAlign.START, UiAlign.CENTER)
        .borderRadius(theme.radius)
        .foreground(colors.text)
        .cursor(if (interactive) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
        .focusable()
        .then(theme.focusRing())
        .then(theme.disabledLook())
        .disabled(!interactive)
        .onClick { toggle() }
        .onKeyInput { event -> activatesControl(event.key).also { if (it) toggle() } }
    val track: UiContent = {
        Box(
            modifier = Modifier
                .size(UiLength.Px(size.track), UiLength.Px(size.height))
                .borderRadius(size.height / 2f)
                .background(lerpColor(colors.track, colors.accent, progress))
                .border(1f, lerpColor(colors.border, colors.accent, progress), size.height / 2f),
        ) {
            Box(
                modifier = Modifier
                    .size(UiLength.Px(size.knob), UiLength.Px(size.knob))
                    .position(
                        size.inset + (size.track - size.knob - size.inset * 2f) * progress,
                        (size.height - size.knob) / 2f,
                    )
                    .borderRadius(size.knob / 2f)
                    .background(lerpColor(colors.textMuted, colors.onAccent, progress)),
            )
        }
    }
    val text: UiContent = {
        if (label != null || description != null) {
            Column(modifier = Modifier.gap(0f)) {
                if (label != null) {
                    Text(label, modifier = Modifier.textWrap(false))
                }
                if (description != null) {
                    Text(
                        description,
                        modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
                    )
                }
            }
        }
    }
    Row(id = id, modifier = row then modifier) {
        if (labelFirst) {
            text()
            Box(modifier = Modifier.grow(1f))
            track()
        } else {
            track()
            text()
        }
    }
}

private const val SWITCH_MILLIS = 140L
