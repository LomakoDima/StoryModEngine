package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiPopupAlignment
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.captureTab
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.panel
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.brigadier.StringReader
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW

object ConsoleHistory {

    private const val LIMIT = 60

    val entries = mutableStateListOf<String>()

    fun remember(command: String) {
        entries.removeIf { it == command }
        entries.add(command)
        while (entries.size > LIMIT) entries.removeAt(0)
    }
}

private class Completion(val label: String, val applied: String)

@Composable
fun ConsoleCommandBar() {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    var text by remember { mutableStateOf("") }
    var anchor by remember { mutableStateOf(UiRect(0f, 0f, 0f, 0f)) }
    var highlight by remember { mutableStateOf(0) }
    var historyIndex by remember { mutableStateOf(-1) }
    val completions = remember(text) { complete(text) }

    fun submit() {
        val command = text.trim().removePrefix("/")
        if (command.isEmpty()) return
        ConsoleHistory.remember(command)
        historyIndex = -1
        text = ""
        highlight = 0
        EngineLog.channel("Console").info("> /{}", command)
        val connection = Minecraft.getInstance().player?.connection
        if (connection == null) {
            EngineLog.channel("Console").warn("Not connected to a world - cannot run the command")
            return
        }
        connection.sendCommand(command)
    }

    fun accept(index: Int) {
        val completion = completions.getOrNull(index) ?: return
        text = completion.applied
        highlight = 0
    }

    fun recall(delta: Int) {
        val entries = ConsoleHistory.entries
        if (entries.isEmpty()) return
        val raw = historyIndex + delta
        val next = when {
            historyIndex < 0 && delta < 0 -> entries.lastIndex
            historyIndex < 0 -> return
            raw > entries.lastIndex -> -1
            else -> raw.coerceAtLeast(0)
        }
        historyIndex = next
        text = if (next < 0) "" else "/" + entries[next]
    }

    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .captureTab()
            .onKeyInput { event ->
                when (event.key) {
                    GLFW.GLFW_KEY_TAB -> {
                        accept(highlight)
                        true
                    }
                    GLFW.GLFW_KEY_UP -> {
                        if (completions.isNotEmpty()) {
                            highlight = (highlight - 1 + completions.size) % completions.size
                        } else {
                            recall(-1)
                        }
                        true
                    }
                    GLFW.GLFW_KEY_DOWN -> {
                        if (completions.isNotEmpty()) {
                            highlight = (highlight + 1) % completions.size
                        } else {
                            recall(1)
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .onPlaced { anchor = it },
        ) {
            Icon("console", theme.metrics.iconSmall, colors.accent)
            Box(modifier = Modifier.grow(1f)) {
                TextField(
                    text,
                    { value ->
                        text = value
                        highlight = 0
                        historyIndex = -1
                    },
                    placeholder = "Команда, например /sme vfx stats",
                    onSubmit = { submit() },
                    modifier = Modifier.width(UiLength.Percent(100f)),
                )
            }
            Box(
                modifier = Modifier
                    .size(UiLength.Px(theme.metrics.controlHeightSmall), UiLength.Px(theme.metrics.controlHeightSmall))
                    .centerItems()
                    .borderRadius(UiRadius.SM)
                    .cursor(if (text.isBlank()) UiCursorShape.NOT_ALLOWED else UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onClick { submit() },
            ) {
                Icon("play", theme.metrics.iconSmall, if (text.isBlank()) colors.textDisabled else colors.textMuted)
            }
        }
        if (completions.isNotEmpty() && text.isNotBlank()) {
            Popup(anchorBounds = anchor, alignment = UiPopupAlignment.ABOVE_START, dismissOnOutside = false) {
                Column(
                    modifier = Modifier
                        .width(UiLength.Px(260f))
                        .clip()
                        .then(theme.panel(level = 2, floating = true)),
                ) {
                    for (index in completions.indices) {
                        val completion = completions[index]
                        val active = index == highlight
                        Row(
                            modifier = Modifier
                                .width(UiLength.Percent(100f))
                                .padding(UiSpacing.SM, UiSpacing.XXS)
                                .background(if (active) colors.surfaceSelected else 0)
                                .cursor(UiCursorShape.POINTER)
                                .hovered { background(if (active) colors.surfaceSelectedHover else colors.surfaceHover) }
                                .onClick { accept(index) },
                        ) {
                            Text(
                                completion.label,
                                modifier = Modifier
                                    .width(UiLength.Percent(100f))
                                    .textWrap(false)
                                    .textOverflow(UiTextOverflow.ELLIPSIS)
                                    .textStyle(UiTextRole.CAPTION, if (active) colors.text else colors.textMuted),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun complete(input: String): List<Completion> {
    val command = input.removePrefix("/")
    if (command.isBlank()) return emptyList()
    val connection = Minecraft.getInstance().player?.connection ?: return emptyList()
    return try {
        val dispatcher = connection.commands
        val parse = dispatcher.parse(StringReader(command), connection.suggestionsProvider)
        val suggestions = dispatcher.getCompletionSuggestions(parse).getNow(null) ?: return emptyList()
        suggestions.list.take(MAX_COMPLETIONS).map { suggestion ->
            Completion(suggestion.text, "/" + suggestion.apply(command))
        }
    } catch (e: Exception) {
        emptyList()
    }
}

private const val MAX_COMPLETIONS = 8
