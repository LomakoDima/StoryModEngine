package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import org.lwjgl.glfw.GLFW

@Composable
fun Tabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val look = Modifier
        .gap(2f)
        .padding(2f)
        .alignItems(UiAlign.START, UiAlign.CENTER)
        .background(colors.surface)
        .borderRadius(theme.radius + 2f)
        .focusable()
        .then(theme.focusRing(theme.radius + 2f))
        .then(theme.disabledLook())
        .disabled(!enabled)
        .onKeyInput { event ->
            val delta = when (event.key) {
                GLFW.GLFW_KEY_RIGHT -> 1
                GLFW.GLFW_KEY_LEFT -> -1
                else -> 0
            }
            if (delta == 0 || tabs.isEmpty()) {
                false
            } else {
                val current = selected.coerceIn(0, tabs.lastIndex)
                onSelect((current + delta + tabs.size) % tabs.size)
                true
            }
        }
    Row(id = id, modifier = look then modifier) {
        tabs.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .padding(8f, 3f)
                    .borderRadius(theme.radius)
                    .background(if (active) colors.accent else withAlpha(colors.surfaceHover, 0))
                    .foreground(if (active) colors.onAccent else colors.textMuted)
                    .cursor(UiCursorShape.POINTER)
                    .then(theme.transitions("background", "color"))
                    .hovered { if (active) this else background(colors.surfaceHover).foreground(colors.text) }
                    .onClick { if (!active) onSelect(index) },
            ) {
                Text(label, modifier = Modifier.textWrap(false))
            }
        }
    }
}
