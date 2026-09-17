package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.remember

@Composable
fun TextField(
    value: String,
    onValueChange: ((String) -> Unit)?,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 5,
    filter: UiTextFilter = UiTextFilter.ANY,
    maxLength: Int = Int.MAX_VALUE,
    password: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val state = remember { UiTextEditState() }
    state.configure(
        value, placeholder, singleLine, maxLines, readOnly, enabled, password, filter, maxLength,
        onValueChange, onSubmit, colors.caret, colors.selection, colors.textMuted,
    )

    val look = Modifier
        .size(UiLength.Px(140f), UiLength.Fit)
        .padding(5f, 4f)
        .background(colors.surface)
        .border(1f, colors.border, theme.radius)
        .foreground(colors.text)
        .cursor(UiCursorShape.TEXT)
        .focusable()
        .then(theme.transitions("border", "background"))
        .hovered { border(1f, colors.borderHover, theme.radius) }
        .focused { border(1f, colors.accent, theme.radius) }
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onFocus {
            state.focused = true
            onFocusChange?.invoke(true)
        }
        .onUnfocus {
            state.focused = false
            onFocusChange?.invoke(false)
        }
        .onPress { event -> state.pointerPressed(event.x, event.y, event.clickCount, event.isShift) }
        .onDrag { event -> state.pointerDragged(event.x, event.y) }
        .onKeyInput { event -> state.keyPressed(event.key) }
        .onCharInput { event -> state.charTyped(event.char) }
        .onWheel { event -> state.wheel(event.scrollAmount) }

    Box(id = id, modifier = look then modifier) {
        TextEdit(state)
    }
}

@Composable
private fun TextEdit(state: UiTextEditState) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.TEXT_EDIT) },
        update = {
            set(state) { textEdit = it }
            set(TextEditModifier) { modifier = it }
        },
    )
}

private val TextEditModifier = Modifier.width(UiLength.Fill).clip().inputTransparent()
