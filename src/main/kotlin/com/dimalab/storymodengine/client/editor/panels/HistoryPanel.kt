package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

private class HistoryRow(val index: Int, val title: String, val icon: String)

@Composable
fun HistoryPanel() {
    val colors = LocalUiTheme.current.colors
    val entries = EditorHistory.entries
    val position = EditorHistory.position
    val rows = listOf(HistoryRow(0, "Начало сессии", "home")) + entries.mapIndexed { index, command -> HistoryRow(index + 1, command.title, command.icon) }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Button({ EditorHistory.undo() }, enabled = EditorHistory.canUndo, variant = UiButtonVariant.GHOST) {
                Row(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
                    Icon("undo", 10f)
                    Text("Отменить", modifier = Modifier.textWrap(false).shrink(false))
                }
            }
            Button({ EditorHistory.redo() }, enabled = EditorHistory.canRedo, variant = UiButtonVariant.GHOST) {
                Row(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
                    Icon("redo", 10f)
                    Text("Повторить", modifier = Modifier.textWrap(false).shrink(false))
                }
            }
            Box(modifier = Modifier.grow(1f))
            Button("Очистить", { EditorHistory.clear() }, enabled = entries.isNotEmpty(), variant = UiButtonVariant.GHOST)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.width(UiLength.Percent(100f)).grow(1f).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x30)),
        ) {
            items(rows, key = { it.index }) { row ->
                val current = row.index == position
                val future = row.index > position
                Row(
                    modifier = Modifier
                        .width(UiLength.Percent(100f))
                        .padding(5f, 3f)
                        .gap(5f)
                        .alignItems(UiAlign.START, UiAlign.CENTER)
                        .background(if (current) withAlpha(colors.accent, 0x60) else 0)
                        .cursor(UiCursorShape.POINTER)
                        .hovered { background(if (current) withAlpha(colors.accent, 0x80) else colors.surfaceHover) }
                        .onClick { EditorHistory.jumpTo(row.index) },
                ) {
                    Icon(row.icon, 10f, if (future) withAlpha(colors.textMuted, 0x80) else colors.text)
                    Text(
                        row.title,
                        modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(if (future) withAlpha(colors.textMuted, 0xA0) else colors.text),
                    )
                    if (current) {
                        Text("●", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.accentHover))
                    }
                }
            }
        }
        Text(
            "${entries.size} шагов · Ctrl+Z / Ctrl+Y",
            modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
        )
    }
}
