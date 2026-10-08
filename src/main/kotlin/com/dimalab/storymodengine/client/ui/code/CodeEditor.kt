package com.dimalab.storymodengine.client.ui.code

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.IconButton
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRadius
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.autoFocus
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.captureTab
import com.dimalab.storymodengine.client.ui.centerItems
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.focusable
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.interactive
import com.dimalab.storymodengine.client.ui.onCharInput
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onFocus
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onRelease
import com.dimalab.storymodengine.client.ui.onUnfocus
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textInput
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import org.lwjgl.glfw.GLFW
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class CodeMarker(val line: Int, val col: Int, val endCol: Int, val error: Boolean, val message: String)

class CodeEditorState(val buffer: CodeBuffer) {

    var scrollY = 0f
    var scrollX = 0f
    var focused by mutableStateOf(false)
    var focusGeneration by mutableStateOf(0)
    var markers: List<CodeMarker> = emptyList()
    var onFrame: (() -> Unit)? = null

    val search = CodeSearch()
    var completionProvider: CompletionProvider? = null
    var definitionProvider: ((CodePos) -> Boolean)? = null
    var linkProvider: ((CodePos) -> IntRange?)? = null
    var hoverProvider: ((CodePos) -> String?)? = null

    var completion: CompletionSession? = null
        internal set

    internal var lineHeight = 12f
    internal var charWidth = 6f
    internal var gutterWidth = 30f
    internal var monospace = true
    internal var viewWidth = 0f
    internal var viewHeight = 0f
    internal var reveal = true
    internal var revealCenter = false
    internal var mode = Drag.NONE
    internal var scrollGrab = 0f
    internal var pointerX = -1f
    internal var pointerY = -1f
    internal var popup: FloatArray? = null
    internal var hoverPos: CodePos? = null
    internal var hoverSince = 0L

    private var cacheVersion = -1
    internal var highlighted: Array<HighlightedLine> = emptyArray()
    internal var widestLine = 0
    private val history = ArrayDeque<CodePos>()

    internal enum class Drag { NONE, TEXT, SCROLL }

    val visibleLines: Int get() = max(1, floor(viewHeight / lineHeight).toInt())

    fun jumpTo(line: Int, col: Int, remember: Boolean = true) {
        if (remember) {
            history.addLast(buffer.caret)
            while (history.size > 50) history.removeFirst()
        }
        completion = null
        buffer.moveTo(line, col)
        reveal = true
        revealCenter = true
        focusGeneration++
    }

    fun selectRange(line: Int, start: Int, end: Int) {
        buffer.select(CodePos(line, start), CodePos(line, end))
        reveal = true
        val top = line * lineHeight
        revealCenter = top < scrollY || top + lineHeight > scrollY + viewHeight
    }

    fun back(): Boolean {
        val target = history.removeLastOrNull() ?: return false
        jumpTo(target.line, target.col, remember = false)
        return true
    }

    fun openSearch(replace: Boolean) {
        if (buffer.hasSelection && buffer.selectionStart.line == buffer.selectionEnd.line) search.query = buffer.selectedText()
        search.open = true
        if (replace) search.replaceOpen = true
        search.focusGeneration++
        completion = null
    }

    fun closeSearch() {
        search.open = false
        focusGeneration++
    }

    fun currentMatch(): Int {
        if (!buffer.hasSelection) return -1
        val start = buffer.selectionStart
        val end = buffer.selectionEnd
        if (start.line != end.line) return -1
        return search.matches(buffer).indexOfFirst { it.line == start.line && it.start == start.col && it.end == end.col }
    }

    fun findNext(backward: Boolean = false): Boolean {
        val matches = search.matches(buffer)
        if (matches.isEmpty()) return false
        val target = if (backward) {
            val from = buffer.selectionStart
            matches.lastOrNull { CodePos(it.line, it.start) < from } ?: matches.last()
        } else {
            val from = buffer.selectionEnd
            matches.firstOrNull { CodePos(it.line, it.start) >= from } ?: matches.first()
        }
        selectRange(target.line, target.start, target.end)
        return true
    }

    fun replaceCurrent() {
        val index = currentMatch()
        if (index >= 0) buffer.insert(search.replacementFor(buffer.selectedText()))
        findNext()
    }

    fun replaceAll(): Int {
        val matches = search.matches(buffer)
        if (matches.isEmpty()) return 0
        val edits = matches.map { match ->
            val text = buffer.line(match.line).substring(match.start, match.end)
            Triple(CodePos(match.line, match.start), CodePos(match.line, match.end), search.replacementFor(text))
        }
        buffer.replaceMany(edits)
        return edits.size
    }

    fun requestCompletion(explicit: Boolean, typed: Char? = null) {
        val request = completionProvider?.complete(buffer, explicit, typed)
        if (request == null || request.items.isEmpty()) {
            completion = null
            return
        }
        completion = CompletionSession(request.line, request.from, request.items)
        updateCompletion(explicit)
    }

    fun updateCompletion(explicit: Boolean = false) {
        val session = completion ?: return
        if (buffer.hasSelection || buffer.caretLine != session.line || buffer.caretCol < session.from) {
            completion = null
            return
        }
        val prefix = buffer.line(session.line).substring(session.from, buffer.caretCol)
        session.filter(prefix)
        if (session.items.isEmpty() || (!explicit && session.items.size == 1 && session.items[0].insert == prefix)) completion = null
    }

    fun acceptCompletion(item: CompletionItem? = completion?.current) {
        val session = completion ?: return
        completion = null
        if (item == null) return
        val text = buffer.line(session.line)
        var end = buffer.caretCol
        while (end < text.length && isWordChar(text[end])) end++
        buffer.insertSnippet(CodePos(session.line, session.from), CodePos(session.line, end), item.insert)
        reveal = true
        if (item.retrigger) requestCompletion(true)
    }

    internal fun refresh() {
        if (cacheVersion == buffer.textVersion) return
        cacheVersion = buffer.textVersion
        var state = SmeHighlighter.NORMAL
        var widest = 0
        highlighted = Array(buffer.lineCount) { index ->
            val text = buffer.line(index)
            if (text.length > widest) widest = text.length
            SmeHighlighter.highlight(text, state).also { state = it.endState }
        }
        widestLine = widest
    }

    internal fun textX(): Float = gutterWidth + PADDING - scrollX

    internal fun positionAt(x: Float, y: Float): CodePos {
        val line = floor((y + scrollY) / lineHeight).toInt().coerceIn(0, buffer.lineCount - 1)
        val col = Math.round((x - textX()) / charWidth).coerceIn(0, buffer.line(line).length)
        return CodePos(line, col)
    }

    internal fun charAt(x: Float, y: Float): CodePos? {
        if (x < gutterWidth) return null
        val line = floor((y + scrollY) / lineHeight).toInt()
        if (line !in 0 until buffer.lineCount) return null
        val col = floor((x - textX()) / charWidth).toInt()
        if (col < 0 || col >= buffer.line(line).length) return null
        return CodePos(line, col)
    }

    internal fun clampScroll() {
        val maxY = max(0f, (buffer.lineCount - 1) * lineHeight)
        scrollY = scrollY.coerceIn(0f, maxY)
        val maxX = max(0f, widestLine * charWidth + PADDING * 2 + charWidth * 4 - (viewWidth - gutterWidth))
        scrollX = scrollX.coerceIn(0f, maxX)
    }

    internal fun revealCaret() {
        val top = buffer.caretLine * lineHeight
        if (revealCenter) {
            scrollY = top - viewHeight / 2f
        } else {
            if (top < scrollY) scrollY = top
            if (top + lineHeight > scrollY + viewHeight) scrollY = top + lineHeight - viewHeight
        }
        val x = buffer.caretCol * charWidth
        val textWidth = viewWidth - gutterWidth - PADDING * 2 - SCROLLBAR
        if (x < scrollX) scrollX = max(0f, x - charWidth * 8)
        if (x > scrollX + textWidth) scrollX = x - textWidth + charWidth * 8
        reveal = false
        revealCenter = false
        clampScroll()
    }

    internal fun keyPressed(key: Int, shift: Boolean, control: Boolean, alt: Boolean, readOnly: Boolean): Boolean {
        val session = completion
        if (session != null) {
            val rows = min(POPUP_ROWS, session.items.size)
            when (key) {
                GLFW.GLFW_KEY_UP -> { session.move(-1, rows); return true }
                GLFW.GLFW_KEY_DOWN -> { session.move(1, rows); return true }
                GLFW.GLFW_KEY_PAGE_UP -> { session.move(-rows, rows); return true }
                GLFW.GLFW_KEY_PAGE_DOWN -> { session.move(rows, rows); return true }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> if (!control && !shift) {
                    acceptCompletion()
                    return true
                }
                GLFW.GLFW_KEY_ESCAPE -> { completion = null; return true }
                GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END -> completion = null
            }
        }
        when {
            control && key == GLFW.GLFW_KEY_SPACE -> { if (!readOnly) requestCompletion(true); return true }
            control && key == GLFW.GLFW_KEY_F -> { openSearch(false); return true }
            control && key == GLFW.GLFW_KEY_H -> { if (!readOnly) openSearch(true); return true }
            control && key == GLFW.GLFW_KEY_B -> return definitionProvider?.invoke(buffer.caret) ?: false
            key == GLFW.GLFW_KEY_F12 -> return definitionProvider?.invoke(buffer.caret) ?: false
            key == GLFW.GLFW_KEY_F3 -> { findNext(shift); return true }
            alt && key == GLFW.GLFW_KEY_LEFT -> return back()
            key == GLFW.GLFW_KEY_ESCAPE && search.open -> { closeSearch(); return true }
        }
        if (readOnly && !control) return false
        val handled = buffer.keyPressed(key, shift, control, alt, visibleLines - 1)
        if (handled) {
            reveal = true
            if (completion != null) updateCompletion()
        }
        return handled
    }

    internal fun charTyped(c: Char) {
        buffer.charTyped(c)
        reveal = true
        if (completion != null && isWordChar(c)) {
            updateCompletion()
            return
        }
        completion = null
        requestCompletion(false, c)
    }

    companion object {
        const val FONT = "storymodengine:jetbrains_mono"
        const val FONT_SIZE = 9.5f
        const val LINE_HEIGHT = 12f
        const val PADDING = 6f
        const val SCROLLBAR = 8f
        const val POPUP_ROWS = 10
        const val POPUP_ROW = 12f

        fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '.' || c == ':' || c == '/'
    }
}

private const val HOVER_DELAY_MILLIS = 450L

private object CodeColors {
    const val BACKGROUND = 0xFF16181D.toInt()
    const val GUTTER = 0xFF16181D.toInt()
    const val GUTTER_TEXT = 0xFF5A6070.toInt()
    const val GUTTER_ACTIVE = 0xFFC8CDD8.toInt()
    const val CURRENT_LINE = 0x14FFFFFF
    const val SELECTION = 0x663A6EA5
    const val SELECTION_UNFOCUSED = 0x40505A6A
    const val CARET = 0xFFE8ECF4.toInt()
    const val BRACKET = 0x50C8CDD8
    const val ERROR = 0xFFF0524F.toInt()
    const val WARNING = 0xFFE0A93B.toInt()
    const val TOOLTIP = 0xF0252830.toInt()
    const val TOOLTIP_BORDER = 0xFF3A3F4B.toInt()
    const val SCROLL_THUMB = 0x40C8CDD8
    const val SCROLL_THUMB_ACTIVE = 0x70C8CDD8
    const val INDENT_GUIDE = 0x14FFFFFF
    const val MATCH = 0x38E8C46A
    const val MATCH_CURRENT = 0xC0E8C46A.toInt()
    const val MATCH_MARK = 0xA0E8C46A.toInt()
    const val LINK = 0xFF6FB3FF.toInt()
    const val POPUP = 0xF81E2128.toInt()
    const val POPUP_SELECTED = 0xFF2C4A6E.toInt()
    const val POPUP_TEXT = 0xFFD4D4D4.toInt()
    const val POPUP_DETAIL = 0xFF7A8294.toInt()
    const val POPUP_MATCH = 0xFF8CC4FF.toInt()
}

@Composable
fun CodeEditor(state: CodeEditorState, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    val buffer = state.buffer
    buffer.clipboardGet = { Minecraft.getInstance().keyboardHandler.clipboard }
    buffer.clipboardSet = { Minecraft.getInstance().keyboardHandler.clipboard = it }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).then(modifier)) {
        if (state.search.open) CodeFindBar(state, readOnly)
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            key(state.focusGeneration) {
                Canvas(
                    id = "code_editor",
                    modifier = Modifier
                        .size(UiLength.Percent(100f), UiLength.Percent(100f))
                        .clip()
                        .cursor(UiCursorShape.TEXT)
                        .focusable()
                        .captureTab()
                        .textInput()
                        .autoFocus(true)
                        .onFocus { state.focused = true }
                        .onUnfocus {
                            state.focused = false
                            state.completion = null
                        }
                        .onPress { event -> press(state, event.button, event.localX, event.localY, event.clickCount, event.isShift, event.isControl) }
                        .onDrag { event ->
                            when (state.mode) {
                                CodeEditorState.Drag.SCROLL -> scrollTo(state, event.localY)
                                CodeEditorState.Drag.TEXT -> {
                                    val pos = state.positionAt(event.localX, event.localY)
                                    buffer.moveTo(pos.line, pos.col, extend = true)
                                    state.reveal = true
                                }
                                else -> Unit
                            }
                        }
                        .onRelease { state.mode = CodeEditorState.Drag.NONE }
                        .onWheel { event ->
                            val popup = state.popup
                            val session = state.completion
                            if (popup != null && session != null && inside(popup, state.pointerX, state.pointerY)) {
                                val rows = min(CodeEditorState.POPUP_ROWS, session.items.size)
                                session.scroll = (session.scroll - event.scrollAmount.toInt()).coerceIn(0, max(0, session.items.size - rows))
                                return@onWheel true
                            }
                            if (event.isShift) {
                                state.scrollX -= event.scrollAmount * state.charWidth * 8f
                            } else {
                                state.scrollY -= event.scrollAmount * state.lineHeight * 3f
                            }
                            state.clampScroll()
                            true
                        }
                        .onKeyInput { event -> state.keyPressed(event.key, event.isShift, event.isControl, event.isAlt, readOnly) }
                        .onCharInput { event ->
                            if (readOnly || (event.isControl && !event.isAlt)) return@onCharInput false
                            state.charTyped(event.char)
                            true
                        },
                ) { drawEditor(state) }
            }
        }
    }
}

private fun inside(rect: FloatArray, x: Float, y: Float): Boolean = x >= rect[0] && y >= rect[1] && x < rect[0] + rect[2] && y < rect[1] + rect[3]

private fun press(state: CodeEditorState, button: Int, x: Float, y: Float, clicks: Int, shift: Boolean, control: Boolean) {
    if (button != 0) return
    val buffer = state.buffer
    val popup = state.popup
    val session = state.completion
    if (popup != null && session != null && inside(popup, x, y)) {
        val row = floor((y - popup[1] - 2f) / CodeEditorState.POPUP_ROW).toInt() + session.scroll
        session.items.getOrNull(row)?.let { state.acceptCompletion(it) }
        return
    }
    state.completion = null
    if (x >= state.viewWidth - CodeEditorState.SCROLLBAR) {
        state.mode = CodeEditorState.Drag.SCROLL
        val thumb = thumb(state)
        state.scrollGrab = if (y in thumb.first..thumb.first + thumb.second) y - thumb.first else thumb.second / 2f
        scrollTo(state, y)
        return
    }
    if (control && !shift) {
        val target = state.charAt(x, y)
        if (target != null && state.definitionProvider?.invoke(target) == true) return
    }
    state.mode = CodeEditorState.Drag.TEXT
    if (x < state.gutterWidth) {
        val pos = state.positionAt(state.gutterWidth, y)
        buffer.selectLine(pos.line)
        return
    }
    val pos = state.positionAt(x, y)
    when {
        clicks >= 3 -> buffer.selectLine(pos.line)
        clicks == 2 -> buffer.selectWordAt(pos.line, pos.col)
        else -> buffer.moveTo(pos.line, pos.col, extend = shift)
    }
}

@Composable
private fun CodeFindBar(state: CodeEditorState, readOnly: Boolean) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    val search = state.search
    val buffer = state.buffer
    buffer.version
    val matches = search.matches(buffer)
    val current = state.currentMatch()
    val status = when {
        search.query.isEmpty() -> ""
        search.error != null -> "ошибка: ${search.error}"
        matches.isEmpty() -> "нет совпадений"
        current >= 0 -> "${current + 1} из ${matches.size}${if (matches.size >= CodeSearch.LIMIT) "+" else ""}"
        else -> "${matches.size} совп."
    }
    Column(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(4f, 3f)
            .gap(3f)
            .background(colors.surfaceRaised)
            .border(1f, colors.border, 0f)
            .onKeyInput { event ->
                when {
                    event.key == GLFW.GLFW_KEY_ESCAPE -> { state.closeSearch(); true }
                    event.key == GLFW.GLFW_KEY_F3 -> { state.findNext(event.isShift); true }
                    event.isControl && event.key == GLFW.GLFW_KEY_H -> { if (!readOnly) search.replaceOpen = !search.replaceOpen; true }
                    event.isControl && event.key == GLFW.GLFW_KEY_F -> true
                    else -> false
                }
            },
    ) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            if (!readOnly) {
                IconButton(
                    if (search.replaceOpen) "chevron_down" else "chevron_right",
                    onClick = { search.replaceOpen = !search.replaceOpen },
                    tooltip = "Заменить (Ctrl+H)",
                    size = 16f,
                )
            }
            key(search.focusGeneration) {
                TextField(
                    search.query,
                    { search.query = it },
                    placeholder = "Найти",
                    onSubmit = { state.findNext(Screen.hasShiftDown()) },
                    modifier = Modifier.width(UiLength.Px(190f)).autoFocus(),
                )
            }
            SearchToggle("Aa", search.caseSensitive, "Учитывать регистр") { search.caseSensitive = !search.caseSensitive }
            SearchToggle("ab", search.wholeWord, "Слово целиком") { search.wholeWord = !search.wholeWord }
            SearchToggle(".*", search.regex, "Регулярное выражение") { search.regex = !search.regex }
            Text(status, modifier = Modifier.grow(1f).textWrap(false).textStyle(UiTextRole.CAPTION, if (search.error != null || (matches.isEmpty() && search.query.isNotEmpty())) 0xFFF0524F.toInt() else colors.textMuted))
            IconButton("chevron_up", onClick = { state.findNext(true) }, tooltip = "Предыдущее (Shift+F3)", size = 16f, enabled = matches.isNotEmpty())
            IconButton("chevron_down", onClick = { state.findNext(false) }, tooltip = "Следующее (F3 / Enter)", size = 16f, enabled = matches.isNotEmpty())
            IconButton("close", onClick = { state.closeSearch() }, tooltip = "Закрыть (Esc)", size = 16f)
        }
        if (search.replaceOpen && !readOnly) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Box(modifier = Modifier.size(UiLength.Px(16f), UiLength.Px(16f)))
                TextField(
                    search.replacement,
                    { search.replacement = it },
                    placeholder = if (search.regex) "Заменить ($1 — группа)" else "Заменить",
                    onSubmit = { state.replaceCurrent() },
                    modifier = Modifier.width(UiLength.Px(190f)),
                )
                SearchAction("Заменить", "Заменить текущее совпадение", matches.isNotEmpty()) { state.replaceCurrent() }
                SearchAction("Заменить все", "Заменить все совпадения одним шагом отмены", matches.isNotEmpty()) {
                    val count = state.replaceAll()
                    com.dimalab.storymodengine.client.editor.ui.EditorNotifications.info("Заменено", "$count совпадений")
                }
            }
        }
    }
}

@Composable
private fun SearchToggle(label: String, selected: Boolean, tooltip: String, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Tooltip(tooltip) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(20f), UiLength.Px(16f))
                .centerItems()
                .then(if (selected) Modifier.background(colors.accentSubtle).border(1f, colors.accent, UiRadius.SM) else Modifier)
                .then(theme.interactive(radius = UiRadius.SM))
                .onClick { onClick() },
        ) {
            Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (selected) colors.accentHover else colors.textMuted))
        }
    }
}

@Composable
private fun SearchAction(label: String, tooltip: String, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalUiTheme.current
    val colors = theme.colors
    Tooltip(tooltip) {
        Box(
            modifier = Modifier
                .height(UiLength.Px(16f))
                .padding(6f, 0f)
                .centerItems()
                .border(1f, colors.border, UiRadius.SM)
                .then(theme.interactive(radius = UiRadius.SM, enabled = enabled))
                .onClick { if (enabled) onClick() },
        ) {
            Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, if (enabled) colors.text else colors.textDisabled))
        }
    }
}

private fun thumb(state: CodeEditorState): Pair<Float, Float> {
    val content = state.buffer.lineCount * state.lineHeight + state.viewHeight - state.lineHeight
    val length = max(18f, state.viewHeight * state.viewHeight / max(content, 1f)).coerceAtMost(state.viewHeight)
    val travel = state.viewHeight - length
    val maxScroll = max(1f, (state.buffer.lineCount - 1) * state.lineHeight)
    return (travel * state.scrollY / maxScroll) to length
}

private fun scrollTo(state: CodeEditorState, y: Float) {
    val (_, length) = thumb(state)
    val travel = max(1f, state.viewHeight - length)
    val maxScroll = max(0f, (state.buffer.lineCount - 1) * state.lineHeight)
    state.scrollY = ((y - state.scrollGrab) / travel).coerceIn(0f, 1f) * maxScroll
    state.clampScroll()
}

private fun UiCanvas.drawEditor(state: CodeEditorState) {
    val buffer = state.buffer
    state.onFrame?.invoke()
    state.refresh()
    state.lineHeight = CodeEditorState.LINE_HEIGHT
    state.charWidth = max(1f, textWidth("M", CodeEditorState.FONT_SIZE, CodeEditorState.FONT))
    state.monospace = kotlin.math.abs(textWidth("i", CodeEditorState.FONT_SIZE, CodeEditorState.FONT) - state.charWidth) < 0.01f
    val digits = max(3, buffer.lineCount.toString().length)
    state.gutterWidth = digits * state.charWidth + 22f
    state.viewWidth = width
    state.viewHeight = height
    state.pointerX = pointerX
    state.pointerY = pointerY
    if (state.reveal) state.revealCaret()
    state.clampScroll()

    val lineHeight = state.lineHeight
    val charWidth = state.charWidth
    val textX = state.textX()
    val textTop = (lineHeight - CodeEditorState.FONT_SIZE) / 2f
    rect(0f, 0f, width, height, CodeColors.BACKGROUND)

    val first = floor(state.scrollY / lineHeight).toInt().coerceAtLeast(0)
    val last = min(buffer.lineCount - 1, ceil((state.scrollY + height) / lineHeight).toInt())
    val caret = buffer.caret
    val selectionStart = buffer.selectionStart
    val selectionEnd = buffer.selectionEnd
    val markersByLine = state.markers.groupBy { it.line }
    val matches = if (state.search.open) state.search.matches(buffer) else emptyList()

    fun lineY(line: Int): Float = line * lineHeight - state.scrollY
    fun colX(col: Int): Float = textX + col * charWidth

    if (!buffer.hasSelection && state.focused) {
        rect(state.gutterWidth, lineY(caret.line), width - state.gutterWidth, lineHeight, CodeColors.CURRENT_LINE)
    }
    if (matches.isNotEmpty()) {
        for (match in matches) {
            if (match.line < first) continue
            if (match.line > last) break
            val selected = buffer.hasSelection && selectionStart == CodePos(match.line, match.start) && selectionEnd == CodePos(match.line, match.end)
            rect(colX(match.start), lineY(match.line), (match.end - match.start) * charWidth, lineHeight, CodeColors.MATCH, 1f,
                if (selected) 1f else 0f, CodeColors.MATCH_CURRENT)
        }
    }
    if (buffer.hasSelection) {
        val color = if (state.focused) CodeColors.SELECTION else CodeColors.SELECTION_UNFOCUSED
        for (line in max(first, selectionStart.line)..min(last, selectionEnd.line)) {
            val from = if (line == selectionStart.line) selectionStart.col else 0
            val to = if (line == selectionEnd.line) selectionEnd.col else buffer.line(line).length + 1
            val x0 = max(state.gutterWidth, colX(from))
            val x1 = colX(to)
            if (x1 > x0) rect(x0, lineY(line), x1 - x0, lineHeight, color)
        }
    }
    for (line in first..last) {
        val text = buffer.line(line)
        val indent = if (text.isBlank()) indentAround(buffer, line) else CodeBuffer.indentOf(text)
        var level = buffer.indentUnit
        while (level < indent) {
            val x = colX(level) - 0.5f
            if (x > state.gutterWidth) rect(x, lineY(line), 1f, lineHeight, CodeColors.INDENT_GUIDE)
            level += buffer.indentUnit
        }
    }
    if (state.focused) {
        buffer.matchBracket(caret)?.let { (a, b) ->
            for (pos in listOf(a, b)) {
                if (pos.line in first..last) rect(colX(pos.col), lineY(pos.line), charWidth, lineHeight, 0, 1f, 1f, CodeColors.BRACKET)
            }
        }
    }
    for (line in first..last) {
        val text = buffer.line(line)
        val y = lineY(line) + textTop
        val highlighted = state.highlighted.getOrNull(line)
        if (highlighted == null) {
            drawRun(text, 0, text.length, colX(0), y, CodeStyle.PLAIN.color, state)
            continue
        }
        var cursor = 0
        for (span in highlighted.spans) {
            if (span.start > cursor) drawRun(text, cursor, span.start, colX(cursor), y, CodeStyle.PLAIN.color, state)
            drawRun(text, span.start, span.end, colX(span.start), y, span.style.color, state)
            cursor = span.end
        }
        if (cursor < text.length) drawRun(text, cursor, text.length, colX(cursor), y, CodeStyle.PLAIN.color, state)
    }
    for (line in first..last) {
        val markers = markersByLine[line] ?: continue
        for (marker in markers) {
            val text = buffer.line(line)
            val from = marker.col.coerceIn(0, text.length)
            val to = max(from + 1, marker.endCol.coerceAtMost(text.length).coerceAtLeast(from + 1))
            squiggle(colX(from), colX(to), lineY(line) + lineHeight - 2f, if (marker.error) CodeColors.ERROR else CodeColors.WARNING)
        }
    }
    val hover = if (hovered && state.mode == CodeEditorState.Drag.NONE) state.charAt(pointerX, pointerY) else null
    if (hover != state.hoverPos) {
        state.hoverPos = hover
        state.hoverSince = System.currentTimeMillis()
    }
    if (hover != null && Screen.hasControlDown()) {
        state.linkProvider?.invoke(hover)?.let { range ->
            rect(colX(range.first), lineY(hover.line) + lineHeight - 1.5f, (range.last + 1 - range.first) * charWidth, 1f, CodeColors.LINK)
        }
    }
    if (state.focused && (System.currentTimeMillis() - buffer.lastActivityMillis) % 1000L < 600L && caret.line in first..last) {
        rect(colX(caret.col) - 0.5f, lineY(caret.line) + 1f, 1.5f, lineHeight - 2f, CodeColors.CARET)
    }

    rect(0f, 0f, state.gutterWidth, height, CodeColors.GUTTER)
    rect(state.gutterWidth - 1f, 0f, 1f, height, 0x18FFFFFF)
    for (line in first..last) {
        val label = (line + 1).toString()
        val active = line == caret.line
        val color = if (active) CodeColors.GUTTER_ACTIVE else CodeColors.GUTTER_TEXT
        val labelX = state.gutterWidth - 8f - textWidth(label, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
        text(label, labelX, lineY(line) + textTop, color, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
        val markers = markersByLine[line]
        if (markers != null) {
            val error = markers.any { it.error }
            circle(7f, lineY(line) + lineHeight / 2f, 2.5f, if (error) CodeColors.ERROR else CodeColors.WARNING)
        }
    }

    val (thumbY, thumbLength) = thumb(state)
    val barX = width - CodeEditorState.SCROLLBAR
    val total = max(1, buffer.lineCount)
    var lastMark = -10f
    for (match in matches) {
        val y = (match.line + 0.5f) / total * height
        if (y - lastMark < 1f) continue
        lastMark = y
        rect(barX + 1f, y - 0.5f, CodeEditorState.SCROLLBAR - 2f, 1f, CodeColors.MATCH_MARK)
    }
    for (marker in state.markers) {
        val y = (marker.line + 0.5f) / total * height
        rect(barX + 1f, y - 1f, CodeEditorState.SCROLLBAR - 2f, 2f, if (marker.error) CodeColors.ERROR else CodeColors.WARNING)
    }
    val active = state.mode == CodeEditorState.Drag.SCROLL || (hovered && pointerX >= barX)
    rect(barX + 2f, thumbY, CodeEditorState.SCROLLBAR - 4f, thumbLength, if (active) CodeColors.SCROLL_THUMB_ACTIVE else CodeColors.SCROLL_THUMB, 2f)

    state.popup = null
    val session = state.completion
    if (session != null && state.focused) drawCompletion(state, session, colX(session.from), lineY(session.line))
    val overPopup = state.popup?.let { inside(it, pointerX, pointerY) } == true
    if (hovered && state.mode == CodeEditorState.Drag.NONE && !overPopup) drawTooltip(state, markersByLine, hover)
}

private fun UiCanvas.drawCompletion(state: CodeEditorState, session: CompletionSession, anchorX: Float, lineTop: Float) {
    val rows = min(CodeEditorState.POPUP_ROWS, session.items.size)
    if (rows == 0) return
    val rowHeight = CodeEditorState.POPUP_ROW
    val visible = session.items.subList(session.scroll, min(session.items.size, session.scroll + rows))
    val labelWidth = visible.maxOf { textWidth(it.label, CodeEditorState.FONT_SIZE, CodeEditorState.FONT) }
    val detailWidth = min(160f, visible.maxOf { textWidth(it.detail, 8f) })
    val boxWidth = min(width - 8f, max(160f, 22f + labelWidth + 14f + detailWidth + 8f))
    val boxHeight = rows * rowHeight + 4f
    var x = anchorX - 20f
    var y = lineTop + state.lineHeight + 1f
    if (y + boxHeight > height - 2f && lineTop - boxHeight - 1f > 0f) y = lineTop - boxHeight - 1f
    if (x + boxWidth > width - CodeEditorState.SCROLLBAR) x = width - CodeEditorState.SCROLLBAR - boxWidth
    x = max(2f, x)
    state.popup = floatArrayOf(x, y, boxWidth, boxHeight)
    rect(x, y, boxWidth, boxHeight, CodeColors.POPUP, 3f, 1f, CodeColors.TOOLTIP_BORDER)
    for ((index, item) in visible.withIndex()) {
        val rowY = y + 2f + index * rowHeight
        if (session.scroll + index == session.selected) rect(x + 2f, rowY, boxWidth - 4f, rowHeight, CodeColors.POPUP_SELECTED, 2f)
        rect(x + 4f, rowY + 1.5f, 14f, rowHeight - 3f, UiCanvas.withAlphaFraction(item.kind.color, 0.22f), 2f)
        val tagWidth = textWidth(item.kind.tag, 7f)
        text(item.kind.tag, x + 11f - tagWidth / 2f, rowY + (rowHeight - 7f) / 2f, item.kind.color, 7f)
        val labelX = x + 22f
        val textY = rowY + (rowHeight - CodeEditorState.FONT_SIZE) / 2f
        text(item.label, labelX, textY, CodeColors.POPUP_TEXT, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
        val prefix = session.prefix
        if (prefix.isNotEmpty() && item.label.startsWith(prefix, ignoreCase = true)) {
            text(item.label.substring(0, prefix.length), labelX, textY, CodeColors.POPUP_MATCH, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
        }
        if (item.detail.isNotEmpty()) {
            var detail = item.detail
            val room = boxWidth - (labelX - x) - textWidth(item.label, CodeEditorState.FONT_SIZE, CodeEditorState.FONT) - 14f
            while (detail.length > 1 && textWidth(detail, 8f) > room) detail = detail.dropLast(2) + "…"
            if (room > 12f) text(detail, x + boxWidth - 6f - textWidth(detail, 8f), rowY + (rowHeight - 8f) / 2f, CodeColors.POPUP_DETAIL, 8f)
        }
    }
    if (session.items.size > rows) {
        val track = boxHeight - 4f
        val length = max(8f, track * rows / session.items.size)
        val offset = (track - length) * session.scroll / max(1, session.items.size - rows)
        rect(x + boxWidth - 3f, y + 2f + offset, 2f, length, CodeColors.SCROLL_THUMB_ACTIVE, 1f)
    }
}

private fun UiCanvas.drawRun(text: String, from: Int, to: Int, x: Float, y: Float, color: Int, state: CodeEditorState) {
    if (to <= from) return
    if (x > width || x + (to - from) * state.charWidth < state.gutterWidth) return
    if (state.monospace) {
        text(text.substring(from, to), x, y, color, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
        return
    }
    for (index in from until to) {
        val cell = x + (index - from) * state.charWidth
        if (cell > width) return
        val glyph = text[index].toString()
        text(glyph, cell + (state.charWidth - textWidth(glyph, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)) / 2f, y, color, CodeEditorState.FONT_SIZE, CodeEditorState.FONT)
    }
}

private fun indentAround(buffer: CodeBuffer, line: Int): Int {
    var above = line - 1
    while (above >= 0 && buffer.line(above).isBlank()) above--
    var below = line + 1
    while (below < buffer.lineCount && buffer.line(below).isBlank()) below++
    val up = if (above >= 0) CodeBuffer.indentOf(buffer.line(above)) else 0
    val down = if (below < buffer.lineCount) CodeBuffer.indentOf(buffer.line(below)) else 0
    return min(up, down)
}

private fun UiCanvas.squiggle(x0: Float, x1: Float, y: Float, color: Int) {
    val points = ArrayList<UiPoint>()
    var x = x0
    var up = true
    while (x < x1) {
        points += UiPoint(x, if (up) y - 1f else y + 1f)
        x += 2f
        up = !up
    }
    points += UiPoint(x1, if (up) y - 1f else y + 1f)
    polyline(points, 0.9f, color)
}

private fun UiCanvas.drawTooltip(state: CodeEditorState, markersByLine: Map<Int, List<CodeMarker>>, hover: CodePos?) {
    val buffer = state.buffer
    val line = floor((pointerY + state.scrollY) / state.lineHeight).toInt()
    if (line !in 0 until buffer.lineCount) return
    val markers = markersByLine[line].orEmpty()
    val inGutter = pointerX < state.gutterWidth
    val col = floor((pointerX - state.textX()) / state.charWidth).toInt()
    val hits = if (inGutter) markers else markers.filter { col >= it.col && col < max(it.col + 1, it.endCol) }
    val entries = ArrayList<Pair<String, Int>>()
    for (hit in hits) entries += hit.message to if (hit.error) 0xFFF6B3B1.toInt() else 0xFFF3D9A4.toInt()
    if (hover != null && !Screen.hasControlDown() && System.currentTimeMillis() - state.hoverSince > HOVER_DELAY_MILLIS) {
        state.hoverProvider?.invoke(hover)?.let { info -> info.lines().forEach { entries += it to 0xFFD8DEE9.toInt() } }
    }
    if (entries.isEmpty()) return
    val size = 9f
    val padding = 5f
    val boxWidth = min(width - 8f, entries.maxOf { textWidth(it.first, size) } + padding * 2)
    val boxHeight = entries.size * 11f + padding * 2 - 2f
    var x = pointerX + 10f
    var y = (line + 1) * state.lineHeight - state.scrollY + 2f
    if (x + boxWidth > width - 4f) x = width - 4f - boxWidth
    if (y + boxHeight > height - 4f) y = line * state.lineHeight - state.scrollY - boxHeight - 2f
    x = max(4f, x)
    rect(x, y, boxWidth, boxHeight, CodeColors.TOOLTIP, 3f, 1f, CodeColors.TOOLTIP_BORDER)
    for ((index, entry) in entries.withIndex()) {
        text(entry.first, x + padding, y + padding + index * 11f, entry.second, size)
    }
}
