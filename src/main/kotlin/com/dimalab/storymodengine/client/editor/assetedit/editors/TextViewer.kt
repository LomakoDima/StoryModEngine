package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.ToolbarButton
import com.dimalab.storymodengine.client.editor.assetedit.docs.TextDocument
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LazyListState
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rememberLazyListState
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.client.Minecraft
import java.util.Locale

private class TextUi(table: Boolean) {
    var query by mutableStateOf("")
    var pretty by mutableStateOf(false)
    var table by mutableStateOf(table)
    var current by mutableStateOf(0)
}

@Composable
fun rememberTextParts(document: TextDocument): AssetEditorParts {
    if (document.binary) return AssetEditorParts(viewport = { EmptyHint("Двоичный файл — просмотр недоступен") })
    val revision = document.revision
    val ui = remember(document) { TextUi(document.langEntries.isNotEmpty()) }
    val listState = rememberLazyListState()
    val lines = if (ui.pretty) document.prettyLines ?: document.lines else document.lines
    val needle = ui.query.trim().lowercase(Locale.ROOT)
    val showTable = ui.table && document.langEntries.isNotEmpty()
    val rows: List<Pair<String, String>> = remember(document, revision, showTable, needle) {
        if (showTable) document.langEntries.filter { needle.isEmpty() || it.first.lowercase(Locale.ROOT).contains(needle) || it.second.lowercase(Locale.ROOT).contains(needle) } else emptyList()
    }
    val matches: List<Int> = remember(lines, needle, showTable) {
        if (needle.isEmpty() || showTable) emptyList() else lines.indices.filter { lines[it].lowercase(Locale.ROOT).contains(needle) }
    }
    if (ui.current >= matches.size) ui.current = 0

    fun jump(delta: Int) {
        if (matches.isEmpty()) return
        ui.current = (ui.current + delta + matches.size) % matches.size
        listState.scrollToIndex((matches[ui.current] - 3).coerceAtLeast(0))
    }

    return AssetEditorParts(
        actions = {
            BigToolButton("copy", "Копировать", "Скопировать весь текст") {
                Minecraft.getInstance().keyboardHandler.clipboard = lines.joinToString("\n")
            }
            if (document.prettyLines != null) {
                BigToolButton("list_view", "Формат", "Отформатировать JSON", active = ui.pretty) { ui.pretty = !ui.pretty }
            }
            if (document.langEntries.isNotEmpty()) {
                BigToolButton("grid_view", "Таблица", "Ключ — значение", active = ui.table) { ui.table = !ui.table }
            }
        },
        header = {
            TextField(ui.query, {
                ui.query = it
                ui.current = 0
            }, placeholder = "Найти…", onSubmit = { jump(1) }, modifier = Modifier.width(UiLength.Px(160f)))
            if (showTable) {
                HeaderLabel("${rows.size} ключей")
            } else {
                HeaderLabel(if (needle.isEmpty()) "" else if (matches.isEmpty()) "нет совпадений" else "${ui.current + 1} из ${matches.size}")
                ToolbarButton("undo", null, "Предыдущее совпадение", enabled = matches.isNotEmpty()) { jump(-1) }
                ToolbarButton("redo", null, "Следующее совпадение (Enter)", enabled = matches.isNotEmpty()) { jump(1) }
            }
            Box(modifier = Modifier.grow(1f))
            HeaderLabel("${lines.size} строк · .${document.extension}")
        },
        viewport = { TextBody(document, lines, rows, matches, ui, listState, showTable) },
    )
}

@Composable
private fun TextBody(document: TextDocument, lines: List<String>, rows: List<Pair<String, String>>, matches: List<Int>, ui: TextUi, listState: LazyListState, showTable: Boolean) {
    val colors = LocalUiTheme.current.colors
    if (showTable) {
        LazyColumn(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f)) {
            items(rows, key = { it.first }) { (key, value) ->
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(8f).padding(2f, 1f)) {
                    Text(key, modifier = Modifier.width(UiLength.Percent(40f)).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(0xFF8FB8FF.toInt()))
                    Text(value, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
                }
            }
        }
        return
    }
    val active = matches.getOrNull(ui.current)
    val matchSet = remember(matches) { matches.toHashSet() }
    val indices = remember(lines) { lines.indices.toList() }
    LazyColumn(state = listState, modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f)) {
        items(indices, key = { it }) { index ->
            val highlight = when {
                index == active -> withAlpha(0xFFF0B84A.toInt(), 0x50)
                index in matchSet -> withAlpha(colors.accent, 0x30)
                else -> 0
            }
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(6f).background(highlight)) {
                Text((index + 1).toString(), modifier = Modifier.width(UiLength.Px(30f)).textWrap(false).fontFamily("minecraft:default").foreground(withAlpha(colors.textMuted, 0x90)))
                Text(lines[index].ifEmpty { " " }, modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.CLIP).fontFamily("minecraft:default").foreground(colorFor(lines[index], document.isJson)))
            }
        }
    }
}

private fun colorFor(line: String, json: Boolean): Int {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("//") || trimmed.startsWith("#") -> 0xFF6A9955.toInt()
        json && trimmed.startsWith("\"") && trimmed.contains("\":") -> 0xFF9CDCFE.toInt()
        trimmed.startsWith("uniform") || trimmed.startsWith("in ") || trimmed.startsWith("out ") || trimmed.startsWith("void") -> 0xFFC586C0.toInt()
        else -> 0xFFD4D4D4.toInt()
    }
}
