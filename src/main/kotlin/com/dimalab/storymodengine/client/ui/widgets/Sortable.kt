package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

private class SortPayload(val list: Any, val index: Int, val key: Any, val size: Float)

@Composable
fun <T> SortableColumn(
    items: List<T>,
    key: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    gap: Float = 2f,
    id: String? = null,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    val listId = remember { Any() }
    val sizes = remember { HashMap<Any, Float>() }
    var pointerY by remember { mutableStateOf(0f) }
    val dragging = LocalUiDrag.current?.session?.payload as? SortPayload
    val ours = dragging?.takeIf { it.list === listId }
    var rowWidth by remember { mutableStateOf(0f) }

    val insertAt = if (ours == null) -1 else {
        var along = 0f
        var index = 0
        for ((i, item) in items.withIndex()) {
            if (i == ours.index) continue
            val size = sizes[key(item)] ?: 0f
            if (along + size / 2f < pointerY) index++
            along += size + gap
        }
        index
    }

    Column(
        id = id,
        modifier = Modifier
            .gap(gap)
            .onPlaced { if (it.width != rowWidth) rowWidth = it.width }
            .dropTarget(
                accepts = { it is SortPayload && it.list === listId },
                onDragOver = { _, event -> if (event.localY != pointerY) pointerY = event.localY },
                onDrop = { payload, _ ->
                    val row = payload as SortPayload
                    if (insertAt >= 0 && insertAt != row.index) {
                        onMove(row.index, insertAt)
                    }
                    true
                },
            ) then modifier,
    ) {
        var shown = 0
        for ((index, item) in items.withIndex()) {
            val itemKey = key(item)
            if (ours != null && index == ours.index) {
                continue
            }
            if (shown == insertAt) {
                Placeholder(ours!!.size, colors.accent)
            }
            key(itemKey) {
                Box(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .onPlaced { sizes[itemKey] = it.height }
                        .dragSource { start ->
                            if (start.button != 0) {
                                null
                            } else {
                                UiDragOffer(SortPayload(listId, index, itemKey, sizes[itemKey] ?: 0f)) {
                                    Box(modifier = Modifier.width(UiLength.Px(rowWidth))) { itemContent(item) }
                                }
                            }
                        },
                ) {
                    itemContent(item)
                }
            }
            shown++
        }
        if (ours != null && shown == insertAt) {
            Placeholder(ours.size, colors.accent)
        }
    }
}

@Composable
private fun Placeholder(height: Float, accent: Int) {
    key(PLACEHOLDER_KEY) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Px(height))
                .borderRadius(3f)
                .background(withAlpha(accent, 0x30))
                .border(1f, withAlpha(accent, 0x90), 3f),
        )
    }
}

private val PLACEHOLDER_KEY = Any()
