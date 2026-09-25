package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.UiCursorShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class TableColumn<T>(
    val title: String,
    val width: Float,
    val minWidth: Float = 30f,
    val sort: Comparator<T>? = null,
    val align: UiAlign = UiAlign.START,
    val cell: @Composable (T) -> Unit,
)

@Composable
fun <T> DataTable(
    rows: List<T>,
    columns: List<TableColumn<T>>,
    key: (T) -> Any,
    selectedKey: Any? = null,
    onRowClick: ((T) -> Unit)? = null,
    rowHeight: Float = 14f,
    id: String? = null,
    modifier: Modifier = Modifier,
) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val widths = remember(columns.size) { mutableStateListOf<Float>().apply { addAll(columns.map { it.width }) } }
    var sortColumn by remember { mutableStateOf(-1) }
    var sortDirection by remember { mutableStateOf(0) }
    var resizeStartX by remember { mutableStateOf(0f) }
    var resizeStartWidth by remember { mutableStateOf(0f) }

    val sorted = remember(rows, sortColumn, sortDirection) {
        val comparator = columns.getOrNull(sortColumn)?.sort
        if (comparator == null || sortDirection == 0) rows else rows.sortedWith(if (sortDirection > 0) comparator else comparator.reversed())
    }
    val totalWidth = widths.sum()

    Column(
        id = id,
        modifier = Modifier
            .background(withAlpha(0xFF000000.toInt(), 0x40))
            .borderRadius(theme.radius)
            .scrollable(vertical = false, horizontal = true)
            .then(modifier),
    ) {
        Row(modifier = Modifier.width(UiLength.Px(totalWidth)).background(colors.surfaceRaised)) {
            columns.forEachIndexed { index, column ->
                val sortable = column.sort != null
                Box(
                    modifier = Modifier
                        .size(UiLength.Px(widths[index]), UiLength.Px(rowHeight + 2f))
                        .padding(4f, 0f)
                        .then(
                            if (sortable) {
                                Modifier
                                    .cursor(UiCursorShape.POINTER)
                                    .hovered { background(colors.surfaceHover) }
                                    .onClick {
                                        if (sortColumn != index) {
                                            sortColumn = index
                                            sortDirection = 1
                                        } else {
                                            sortDirection = when (sortDirection) {
                                                1 -> -1
                                                -1 -> 0
                                                else -> 1
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    val indicator = if (sortColumn == index) when (sortDirection) {
                        1 -> " ▲"
                        -1 -> " ▼"
                        else -> ""
                    } else ""
                    Text(
                        column.title + indicator,
                        modifier = Modifier
                            .align(column.align, UiAlign.CENTER)
                            .width(UiLength.Px((widths[index] - 10f).coerceAtLeast(4f)))
                            .textOverflow(UiTextOverflow.ELLIPSIS)
                            .fontStyle(bold = true)
                            .foreground(colors.text),
                    )
                    Box(
                        modifier = Modifier
                            .align(UiAlign.END, UiAlign.START)
                            .margin(0f, 0f, -4f, 0f)
                            .size(UiLength.Px(4f), UiLength.Px(rowHeight + 2f))
                            .cursor(UiCursorShape.RESIZE_EW)
                            .hovered { background(withAlpha(colors.accent, 0x80)) }
                            .onPress {
                                resizeStartX = it.x
                                resizeStartWidth = widths[index]
                            }
                            .onDrag { widths[index] = (resizeStartWidth + it.x - resizeStartX).coerceAtLeast(column.minWidth) },
                    )
                }
            }
        }
        LazyColumn(modifier = Modifier.width(UiLength.Px(totalWidth)).grow(1f)) {
            items(sorted.size, key = { key(sorted[it]) }) { rowIndex ->
                val row = sorted[rowIndex]
                val rowKey = key(row)
                val selected = rowKey == selectedKey
                Row(
                    modifier = Modifier
                        .width(UiLength.Px(totalWidth))
                        .background(
                            when {
                                selected -> withAlpha(colors.accent, 0x70)
                                rowIndex % 2 == 1 -> withAlpha(0xFFFFFFFF.toInt(), 0x08)
                                else -> 0
                            },
                        )
                        .hovered { background(if (selected) withAlpha(colors.accent, 0x90) else colors.surfaceHover) }
                        .then(if (onRowClick != null) Modifier.cursor(UiCursorShape.POINTER).onClick { onRowClick(row) } else Modifier),
                ) {
                    columns.forEachIndexed { index, column ->
                        Row(
                            modifier = Modifier
                                .size(UiLength.Px(widths[index]), UiLength.Px(rowHeight))
                                .padding(4f, 0f)
                                .alignItems(column.align, UiAlign.CENTER),
                        ) {
                            column.cell(row)
                        }
                    }
                }
            }
        }
    }
}
