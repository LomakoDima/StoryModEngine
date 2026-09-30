package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonElement

private const val INDENT = 10f
private const val TOGGLE = 9f

private class JsonPalette(val key: Int, val string: Int, val number: Int, val literal: Int, val punct: Int)

@Composable
fun JsonView(root: JsonElement, modifier: Modifier = Modifier) {
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    val colors = LocalUiTheme.current.colors
    val palette = JsonPalette(colors.accent, colors.success, colors.warning, colors.info, colors.textMuted)
    Column(modifier = Modifier.width(UiLength.Percent(100f)).then(modifier)) {
        JsonNode(root, null, 0, "$", true, collapsed, palette)
    }
}

@Composable
private fun JsonNode(
    element: JsonElement,
    name: String?,
    depth: Int,
    path: String,
    last: Boolean,
    collapsed: SnapshotStateMap<String, Boolean>,
    palette: JsonPalette,
) {
    val comma = if (last) "" else ","
    if (!element.isJsonObject && !element.isJsonArray) {
        JsonLine(depth, null, false) {
            JsonKey(name, palette)
            JsonPart(element.toString(), colorOf(element, palette), shrink = true)
            JsonPart(comma, palette.punct)
        }
        return
    }
    val isObject = element.isJsonObject
    val open = if (isObject) "{" else "["
    val close = if (isObject) "}" else "]"
    val size = if (isObject) element.asJsonObject.size() else element.asJsonArray.size()
    if (size == 0) {
        JsonLine(depth, null, false) {
            JsonKey(name, palette)
            JsonPart(open + close + comma, palette.punct)
        }
        return
    }
    val folded = collapsed[path] == true
    JsonLine(depth, { collapsed[path] = !folded }, folded) {
        JsonKey(name, palette)
        if (folded) {
            JsonPart(open, palette.punct)
            JsonPart(" $size ", palette.literal)
            JsonPart(close + comma, palette.punct)
        } else {
            JsonPart(open, palette.punct)
        }
    }
    if (folded) return
    if (isObject) {
        val entries = element.asJsonObject.entrySet().toList()
        for ((index, entry) in entries.withIndex()) {
            key(path + "." + entry.key) {
                JsonNode(entry.value, entry.key, depth + 1, path + "." + entry.key, index == entries.lastIndex, collapsed, palette)
            }
        }
    } else {
        val array = element.asJsonArray
        for (index in 0 until array.size()) {
            key("$path[$index]") {
                JsonNode(array.get(index), null, depth + 1, "$path[$index]", index == array.size() - 1, collapsed, palette)
            }
        }
    }
    JsonLine(depth, null, false) {
        JsonPart(close + comma, palette.punct)
    }
}

@Composable
private fun JsonLine(depth: Int, toggle: (() -> Unit)?, folded: Boolean, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(depth * INDENT, 0f, 0f, 0f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .hovered { background(colors.surfaceHover) }
            .then(if (toggle != null) Modifier.cursor(UiCursorShape.POINTER).onClick { toggle() } else Modifier),
    ) {
        Box(
            modifier = Modifier.size(UiLength.Px(TOGGLE), UiLength.Px(TOGGLE)).alignItems(UiAlign.CENTER, UiAlign.CENTER),
        ) {
            if (toggle != null) {
                Icon(if (folded) "chevron_right" else "chevron_down", 7f, colors.textMuted)
            }
        }
        content()
    }
}

@Composable
private fun JsonKey(name: String?, palette: JsonPalette) {
    if (name == null) return
    JsonPart("\"$name\"", palette.key)
    JsonPart(": ", palette.punct)
}

@Composable
private fun JsonPart(text: String, color: Int, shrink: Boolean = false) {
    if (text.isEmpty()) return
    Text(
        text,
        modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, color)
            .then(if (shrink) Modifier.textOverflow(UiTextOverflow.ELLIPSIS) else Modifier),
    )
}

private fun colorOf(element: JsonElement, palette: JsonPalette): Int {
    if (element.isJsonNull) return palette.literal
    val primitive = element.asJsonPrimitive
    return when {
        primitive.isString -> palette.string
        primitive.isNumber -> palette.number
        else -> palette.literal
    }
}
