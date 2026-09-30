package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.client.ui.text.font.UiFontFace
import com.dimalab.storymodengine.client.ui.text.font.UiFonts
import com.dimalab.storymodengine.client.ui.layout.UiTransforms
import net.minecraft.SharedConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Style
import org.joml.Vector2f
import org.lwjgl.glfw.GLFW
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class UiTextFilter {
    ANY,

    INTEGER,

    DECIMAL;

    fun accepts(text: String): Boolean = when (this) {
        ANY -> true
        INTEGER -> text.isEmpty() || text == "-" || INTEGER_PATTERN.matches(text)
        DECIMAL -> text.isEmpty() || DECIMAL_PATTERN.matches(text)
    }
}

private val INTEGER_PATTERN = Regex("-?\\d+")
private val DECIMAL_PATTERN = Regex("-?\\d*\\.?\\d*")

data class UiTextLine(val start: Int, val end: Int)

class UiTextEditState {

    internal var value: String = ""
    internal var placeholder: String = ""
    internal var singleLine: Boolean = true
    internal var maxLines: Int = 5
    internal var readOnly: Boolean = false
    internal var enabled: Boolean = true
    internal var password: Boolean = false
    internal var filter: UiTextFilter = UiTextFilter.ANY
    internal var maxLength: Int = Int.MAX_VALUE
    internal var onValueChange: ((String) -> Unit)? = null
    internal var onSubmit: (() -> Unit)? = null
    internal var caretColor: Int = -1
    internal var selectionColor: Int = 0x735F8CCD
    internal var placeholderColor: Int = 0xFF8A94A6.toInt()

    var text: String = ""
        private set
    private var reported: String = ""
    var caret: Int = 0
        private set
    var anchor: Int = 0
        private set
    val hasSelection: Boolean get() = caret != anchor
    val selectionStart: Int get() = min(caret, anchor)
    val selectionEnd: Int get() = max(caret, anchor)

    internal var focused: Boolean = false
    internal var caretChangedAt: Long = System.nanoTime()
    private val editable: Boolean get() = enabled && !readOnly

    internal var node: UiNode? = null
    var lines: List<UiTextLine> = listOf(UiTextLine(0, 0))
        private set
    internal var scale: Float = 1f
        private set
    internal var lineHeight: Float = 9f
        private set
    internal var scrollX: Float = 0f
        private set
    internal var scrollY: Float = 0f
        private set
    private var contentWidth = 0f
    private var viewportWidth = 0f
    private var viewportHeight = 0f
    private var revealCaret = true
    private var preferredX: Float? = null

    private var dragClicks = 1
    private var dragFrom = 0
    private var dragTo = 0

    private data class Snapshot(val text: String, val caret: Int, val anchor: Int)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var lastTypedAt = Long.MIN_VALUE
    private val scratch = Vector2f()

    internal fun configure(
        value: String,
        placeholder: String,
        singleLine: Boolean,
        maxLines: Int,
        readOnly: Boolean,
        enabled: Boolean,
        password: Boolean,
        filter: UiTextFilter,
        maxLength: Int,
        onValueChange: ((String) -> Unit)?,
        onSubmit: (() -> Unit)?,
        caretColor: Int,
        selectionColor: Int,
        placeholderColor: Int,
    ) {
        this.value = value
        this.placeholder = placeholder
        this.singleLine = singleLine
        this.maxLines = maxLines
        this.readOnly = readOnly
        this.enabled = enabled
        this.password = password
        this.filter = filter
        this.maxLength = maxLength
        this.onValueChange = onValueChange
        this.onSubmit = onSubmit
        this.caretColor = caretColor
        this.selectionColor = selectionColor
        this.placeholderColor = placeholderColor
    }

    internal fun shown(): String = if (password) "*".repeat(text.length) else text

    internal fun reconcile() {
        if (value == reported) {
            return
        }
        reported = value
        if (value == text) {
            return
        }
        text = value
        caret = caret.coerceIn(0, text.length)
        anchor = anchor.coerceIn(0, text.length)
        undoStack.clear()
        redoStack.clear()
        lastTypedAt = Long.MIN_VALUE
        revealCaret = true
    }

    private fun edit(next: String, nextCaret: Int, typed: Boolean): Boolean {
        if (!editable) {
            return false
        }
        if (next == text) {
            moveCaret(nextCaret, extend = false)
            return false
        }
        if (next.length > maxLength && next.length > text.length) {
            return false
        }
        if (!filter.accepts(next)) {
            return false
        }
        val now = System.nanoTime()
        if (!typed || lastTypedAt == Long.MIN_VALUE || now - lastTypedAt > MERGE_WINDOW_NANOS) {
            undoStack.addLast(Snapshot(text, caret, anchor))
            while (undoStack.size > HISTORY_LIMIT) {
                undoStack.removeFirst()
            }
        }
        lastTypedAt = if (typed) now else Long.MIN_VALUE
        redoStack.clear()
        text = next
        reported = next
        caret = nextCaret.coerceIn(0, next.length)
        anchor = caret
        preferredX = null
        touch()
        onValueChange?.invoke(next)
        return true
    }

    private fun replaceSelection(insertion: String, typed: Boolean): Boolean {
        val start = selectionStart
        val end = selectionEnd
        val room = maxLength - (text.length - (end - start))
        val fitted = if (insertion.length > room) insertion.take(max(0, room)) else insertion
        if (fitted.isEmpty() && start == end) {
            return false
        }
        return edit(text.substring(0, start) + fitted + text.substring(end), start + fitted.length, typed)
    }

    fun insert(raw: String, typed: Boolean = false): Boolean {
        val clean = buildString {
            for (c in raw) {
                when {
                    c == '\n' -> append(if (singleLine) ' ' else '\n')
                    c == '\t' -> append(' ')
                    SharedConstants.isAllowedChatCharacter(c) -> append(c)
                }
            }
        }
        if (clean.isEmpty()) {
            return false
        }
        return replaceSelection(clean, typed)
    }

    internal fun charTyped(c: Char): Boolean {
        if (!editable || !SharedConstants.isAllowedChatCharacter(c)) {
            return false
        }
        insert(c.toString(), typed = true)
        return true
    }

    internal fun keyPressed(key: Int): Boolean {
        val shift = Screen.hasShiftDown()
        val control = Screen.hasControlDown()
        when {
            Screen.isSelectAll(key) -> {
                select(0, text.length)
                return true
            }
            Screen.isCopy(key) -> {
                copySelection()
                return true
            }
            Screen.isCut(key) -> {
                if (editable && copySelection()) {
                    replaceSelection("", typed = false)
                }
                return true
            }
            Screen.isPaste(key) -> {
                if (editable) {
                    insert(Minecraft.getInstance().keyboardHandler.clipboard)
                }
                return true
            }
            control && key == GLFW.GLFW_KEY_Z -> {
                if (shift) redo() else undo()
                return true
            }
            control && key == GLFW.GLFW_KEY_Y -> {
                redo()
                return true
            }
        }
        when (key) {
            GLFW.GLFW_KEY_BACKSPACE -> {
                if (hasSelection) {
                    replaceSelection("", typed = false)
                } else if (caret > 0) {
                    val from = if (control) wordLeft(caret) else caret - 1
                    edit(text.removeRange(from, caret), from, typed = true)
                }
                return true
            }
            GLFW.GLFW_KEY_DELETE -> {
                if (hasSelection) {
                    replaceSelection("", typed = false)
                } else if (caret < text.length) {
                    val to = if (control) wordRight(caret) else caret + 1
                    edit(text.removeRange(caret, to), caret, typed = true)
                }
                return true
            }
            GLFW.GLFW_KEY_LEFT -> {
                val target = when {
                    hasSelection && !shift -> selectionStart
                    control -> wordLeft(caret)
                    else -> max(0, caret - 1)
                }
                moveCaret(target, shift)
                return true
            }
            GLFW.GLFW_KEY_RIGHT -> {
                val target = when {
                    hasSelection && !shift -> selectionEnd
                    control -> wordRight(caret)
                    else -> min(text.length, caret + 1)
                }
                moveCaret(target, shift)
                return true
            }
            GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                if (singleLine) {
                    return false
                }
                moveVertically(if (key == GLFW.GLFW_KEY_UP) -1 else 1, shift)
                return true
            }
            GLFW.GLFW_KEY_HOME -> {
                moveCaret(if (control || singleLine) 0 else lines[lineOf(caret)].start, shift)
                return true
            }
            GLFW.GLFW_KEY_END -> {
                moveCaret(if (control || singleLine) text.length else lines[lineOf(caret)].end, shift)
                return true
            }
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (singleLine) {
                    val submit = onSubmit ?: return false
                    submit()
                    return true
                }
                if (editable) {
                    insert("\n")
                }
                return true
            }
        }
        return false
    }

    private fun copySelection(): Boolean {
        if (!hasSelection || password) {
            return false
        }
        Minecraft.getInstance().keyboardHandler.clipboard = text.substring(selectionStart, selectionEnd)
        return true
    }

    private fun undo() {
        if (!editable) {
            return
        }
        val snapshot = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(Snapshot(text, caret, anchor))
        restore(snapshot)
    }

    private fun redo() {
        if (!editable) {
            return
        }
        val snapshot = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(Snapshot(text, caret, anchor))
        restore(snapshot)
    }

    private fun restore(snapshot: Snapshot) {
        text = snapshot.text
        reported = snapshot.text
        caret = snapshot.caret.coerceIn(0, text.length)
        anchor = snapshot.anchor.coerceIn(0, text.length)
        lastTypedAt = Long.MIN_VALUE
        touch()
        onValueChange?.invoke(text)
    }

    private fun moveCaret(target: Int, extend: Boolean) {
        caret = target.coerceIn(0, text.length)
        if (!extend) {
            anchor = caret
        }
        preferredX = null
        lastTypedAt = Long.MIN_VALUE
        touch()
    }

    internal fun selectAll() = select(0, text.length)

    private fun select(from: Int, to: Int) {
        anchor = from.coerceIn(0, text.length)
        caret = to.coerceIn(0, text.length)
        preferredX = null
        lastTypedAt = Long.MIN_VALUE
        touch()
    }

    private fun moveVertically(delta: Int, extend: Boolean) {
        val line = lineOf(caret)
        val x = preferredX ?: widthBetween(lines[line].start, caret)
        val targetLine = line + delta
        val index = when {
            targetLine < 0 -> 0
            targetLine > lines.lastIndex -> text.length
            else -> indexInLine(targetLine, x)
        }
        moveCaret(index, extend)
        preferredX = x
    }

    private fun touch() {
        caretChangedAt = System.nanoTime()
        revealCaret = true
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    private fun wordLeft(from: Int): Int {
        var i = from
        while (i > 0 && !isWordChar(text[i - 1])) i--
        while (i > 0 && isWordChar(text[i - 1])) i--
        return i
    }

    private fun wordRight(from: Int): Int {
        var i = from
        while (i < text.length && !isWordChar(text[i])) i++
        while (i < text.length && isWordChar(text[i])) i++
        return i
    }

    private fun wordStart(at: Int): Int {
        var i = at
        while (i > 0 && isWordChar(text[i - 1])) i--
        return i
    }

    private fun wordEnd(at: Int): Int {
        var i = at
        while (i < text.length && isWordChar(text[i])) i++
        return i
    }

    internal fun pointerPressed(screenX: Float, screenY: Float, clickCount: Int, extend: Boolean) {
        val index = indexAt(screenX, screenY)
        dragClicks = clickCount
        when (clickCount) {
            2 -> {
                dragFrom = wordStart(index)
                dragTo = wordEnd(index)
                select(dragFrom, dragTo)
            }
            3 -> {
                if (singleLine) {
                    dragFrom = 0
                    dragTo = text.length
                } else {
                    val line = lines[lineOf(index)]
                    dragFrom = line.start
                    dragTo = line.end
                }
                select(dragFrom, dragTo)
            }
            else -> moveCaret(index, extend)
        }
    }

    internal fun pointerDragged(screenX: Float, screenY: Float) {
        val index = indexAt(screenX, screenY)
        if (dragClicks == 2) {
            if (index < dragFrom) select(dragTo, wordStart(index)) else select(dragFrom, wordEnd(index))
        } else if (dragClicks >= 3) {
            if (index < dragFrom) select(dragTo, index) else select(dragFrom, index)
        } else {
            caret = index
            preferredX = null
            touch()
        }
    }

    internal fun wheel(delta: Float): Boolean {
        if (singleLine) {
            return false
        }
        val maxScroll = max(0f, lines.size * lineHeight - viewportHeight)
        val next = (scrollY - delta * lineHeight * 3f).coerceIn(0f, maxScroll)
        if (next == scrollY) {
            return false
        }
        scrollY = next
        return true
    }

    private fun indexAt(screenX: Float, screenY: Float): Int {
        val owner = node ?: return caret
        val local = UiTransforms.toLocal(owner, screenX, screenY, scratch) ?: return caret
        val x = local.x - owner.layoutRect.x + scrollX
        val y = local.y - owner.layoutRect.y + scrollY
        val lineIndex = if (singleLine) 0 else floor(y / lineHeight).toInt().coerceIn(0, lines.lastIndex)
        return indexInLine(lineIndex, x)
    }

    private fun indexInLine(lineIndex: Int, x: Float): Int {
        val line = lines[lineIndex]
        val segment = shown().substring(line.start, line.end)
        val units = x / scale
        if (units <= 0f || segment.isEmpty()) {
            return line.start
        }
        val before = face.indexAtWidth(segment, floor(units)).coerceIn(0, segment.length)
        if (before < segment.length) {
            val left = face.width(segment, 0, before)
            val right = face.width(segment, 0, before + 1)
            if (units - left > right - units) {
                return line.start + before + 1
            }
        }
        return line.start + before
    }

    internal fun lineOf(index: Int): Int {
        var result = 0
        for (i in lines.indices) {
            if (lines[i].start <= index) result = i else break
        }
        return result
    }

    internal fun widthBetween(start: Int, end: Int): Float {
        val shown = shown()
        val from = start.coerceIn(0, shown.length)
        val to = end.coerceIn(from, shown.length)
        return face.width(shown, from, to) * scale
    }

    internal var face: UiFontFace = UiFonts.face(null, bold = false, italic = false)
        private set

    internal fun layout(owner: UiNode, style: UiComputedStyle, maxWidth: Float): FloatArray {
        node = owner
        reconcile()
        face = UiFonts.face(style.fontFamily, style.fontBold, style.fontItalic)
        scale = ((style.fontSize ?: face.lineHeight) / face.lineHeight).coerceAtLeast(0.01f)
        lineHeight = face.lineHeight * scale
        val shown = shown()
        if (singleLine) {
            lines = listOf(UiTextLine(0, text.length))
            contentWidth = face.width(shown) * scale
        } else {
            val result = ArrayList<UiTextLine>()
            if (text.isNotEmpty()) {
                val wrapWidth = if (maxWidth.isFinite()) floor((maxWidth - CARET_WIDTH) / scale).coerceAtLeast(1f) else Float.POSITIVE_INFINITY
                face.splitLines(shown, wrapWidth) { start, end -> result += UiTextLine(start, end) }
            }
            if (result.isEmpty() || text.endsWith('\n')) {
                result += UiTextLine(text.length, text.length)
            }
            lines = result
            contentWidth = result.maxOf { face.width(shown, it.start, it.end) } * scale
        }
        val width = if (maxWidth.isFinite()) maxWidth else contentWidth + CARET_WIDTH
        val visibleLines = if (singleLine) 1 else lines.size.coerceIn(1, maxLines.coerceAtLeast(1))
        return floatArrayOf(width, visibleLines * lineHeight)
    }

    internal fun setViewport(width: Float, height: Float) {
        viewportWidth = width
        viewportHeight = height
        if (revealCaret) {
            revealCaret = false
            val line = lineOf(caret)
            val caretX = widthBetween(lines[line].start, caret)
            val caretY = line * lineHeight
            if (caretX < scrollX) scrollX = caretX
            if (caretX + CARET_WIDTH > scrollX + width) scrollX = caretX + CARET_WIDTH - width
            if (caretY < scrollY) scrollY = caretY
            if (caretY + lineHeight > scrollY + height) scrollY = caretY + lineHeight - height
        }
        scrollX = scrollX.coerceIn(0f, max(0f, contentWidth + CARET_WIDTH - width))
        scrollY = scrollY.coerceIn(0f, max(0f, lines.size * lineHeight - height))
    }

    internal fun caretLit(nowNanos: Long): Boolean = ((nowNanos - caretChangedAt) / BLINK_NANOS) % 2L == 0L

    private companion object {
        const val MERGE_WINDOW_NANOS = 600_000_000L
        const val HISTORY_LIMIT = 100
        const val BLINK_NANOS = 530_000_000L
        const val CARET_WIDTH = 1f
    }
}
