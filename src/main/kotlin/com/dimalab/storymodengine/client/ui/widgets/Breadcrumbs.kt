package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun Breadcrumbs(
    items: List<String>,
    onSelect: (Int) -> Unit,
    maxVisible: Int = 4,
    separator: String = "›",
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var menuAt by remember { mutableStateOf<UiPoint?>(null) }
    val collapse = items.size > maxVisible.coerceAtLeast(3)
    val hidden = if (collapse) (1 until items.size - (maxVisible - 2)).toList() else emptyList()

    Row(id = id, modifier = Modifier.gap(4f).alignItems(UiAlign.START, UiAlign.CENTER).then(modifier)) {
        var first = true
        for (index in items.indices) {
            if (index in hidden) {
                if (index == hidden.first()) {
                    if (!first) Separator(separator)
                    first = false
                    Box(
                        modifier = Modifier
                            .padding(3f, 1f)
                            .borderRadius(theme.radius)
                            .foreground(colors.textMuted)
                            .cursor(UiCursorShape.POINTER)
                            .hovered { background(colors.surfaceHover).foreground(colors.text) }
                            .onClick { menuAt = UiPoint(it.x, it.y) },
                    ) {
                        Text("…", modifier = Modifier.textWrap(false))
                    }
                }
                continue
            }
            if (!first) Separator(separator)
            first = false
            val current = index == items.lastIndex
            Box(
                modifier = Modifier
                    .padding(2f, 1f)
                    .foreground(if (current) colors.text else colors.accentHover)
                    .then(if (current) Modifier.fontStyle(bold = true) else Modifier.cursor(UiCursorShape.POINTER).hovered { foreground(colors.text) }.onClick { onSelect(index) }),
            ) {
                Text(items[index], modifier = Modifier.textWrap(false))
            }
        }
    }
    ContextMenu(
        position = menuAt,
        onDismiss = { menuAt = null },
        menu = menu {
            for (index in hidden) {
                item(items[index]) {
                    menuAt = null
                    onSelect(index)
                }
            }
        },
    )
}

@Composable
private fun Separator(text: String) {
    Text(text, modifier = Modifier.textWrap(false).foreground(LocalUiTheme.current.colors.textMuted))
}
