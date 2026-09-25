package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.render.UiPoint
import org.lwjgl.glfw.GLFW

class TreeState {
    private val expanded = mutableStateMapOf<Any, Boolean>()

    fun isExpanded(key: Any): Boolean = expanded[key] == true

    fun expand(key: Any) {
        expanded[key] = true
    }

    fun collapse(key: Any) {
        expanded.remove(key)
    }

    fun toggle(key: Any) {
        if (isExpanded(key)) collapse(key) else expand(key)
    }

    fun collapseAll() {
        expanded.clear()
    }
}

@Composable
fun rememberTreeState(): TreeState = remember { TreeState() }

private class TreeRow<T>(val node: T, val key: Any, val depth: Int, val parentKey: Any?, val hasChildren: Boolean)

@Composable
fun <T> TreeView(
    roots: List<T>,
    children: (T) -> List<T>?,
    key: (T) -> Any,
    selectedKey: Any?,
    onSelect: (T) -> Unit,
    state: TreeState = rememberTreeState(),
    indent: Float = 10f,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable (node: T, depth: Int) -> Unit,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val listState = rememberLazyListState()

    val rows = ArrayList<TreeRow<T>>()
    fun collect(nodes: List<T>, depth: Int, parent: Any?) {
        for (node in nodes) {
            val nodeKey = key(node)
            val kids = children(node)
            val row = TreeRow(node, nodeKey, depth, parent, !kids.isNullOrEmpty())
            rows += row
            if (row.hasChildren && state.isExpanded(nodeKey)) {
                collect(kids!!, depth + 1, nodeKey)
            }
        }
    }
    collect(roots, 0, null)

    fun select(index: Int) {
        val row = rows.getOrNull(index) ?: return
        onSelect(row.node)
        listState.scrollToIndex(index, animated = false)
    }

    Box(
        id = id,
        modifier = Modifier
            .focusable()
            .then(theme.focusRing())
            .background(withAlpha(0xFF000000.toInt(), 0x40))
            .borderRadius(theme.radius)
            .onKeyInput { event ->
                val current = rows.indexOfFirst { it.key == selectedKey }
                val row = rows.getOrNull(current)
                when (event.key) {
                    GLFW.GLFW_KEY_DOWN -> { select(if (current < 0) 0 else (current + 1).coerceAtMost(rows.lastIndex)); true }
                    GLFW.GLFW_KEY_UP -> { select(if (current < 0) 0 else (current - 1).coerceAtLeast(0)); true }
                    GLFW.GLFW_KEY_HOME -> { select(0); true }
                    GLFW.GLFW_KEY_END -> { select(rows.lastIndex); true }
                    GLFW.GLFW_KEY_RIGHT -> {
                        if (row != null && row.hasChildren) {
                            if (!state.isExpanded(row.key)) state.expand(row.key) else select(current + 1)
                        }
                        true
                    }
                    GLFW.GLFW_KEY_LEFT -> {
                        if (row != null) {
                            if (row.hasChildren && state.isExpanded(row.key)) {
                                state.collapse(row.key)
                            } else if (row.parentKey != null) {
                                select(rows.indexOfFirst { it.key == row.parentKey })
                            }
                        }
                        true
                    }
                    GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                        if (row != null && row.hasChildren) state.toggle(row.key)
                        true
                    }
                    else -> false
                }
            }
            .then(modifier),
    ) {
        LazyColumn(state = listState, modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f)) {
            items(rows, key = { it.key }) { row ->
                val selected = row.key == selectedKey
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(2f + row.depth * indent, 1f, 3f, 1f)
                        .gap(3f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .borderRadius(2f)
                        .background(if (selected) withAlpha(colors.accent, 0x70) else 0)
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
                        .cursor(UiCursorShape.POINTER)
                .onClick { event ->
                            onSelect(row.node)
                            if (event.clickCount == 2 && row.hasChildren) state.toggle(row.key)
                        },
                ) {
                    val open = state.isExpanded(row.key)
                    Canvas(
                        modifier = Modifier
                            .size(UiLength.Px(8f), UiLength.Px(8f))
                            .then(if (row.hasChildren) Modifier.cursor(UiCursorShape.POINTER).onClick { state.toggle(row.key) } else Modifier),
                    ) {
                        if (row.hasChildren) {
                            val c = colors.textMuted
                            if (open) {
                                polygon(listOf(UiPoint(1f, 2.5f), UiPoint(7f, 2.5f), UiPoint(4f, 6.5f)), c)
                            } else {
                                polygon(listOf(UiPoint(2.5f, 1f), UiPoint(6.5f, 4f), UiPoint(2.5f, 7f)), c)
                            }
                        }
                    }
                    content(row.node, row.depth)
                }
            }
        }
    }
}
