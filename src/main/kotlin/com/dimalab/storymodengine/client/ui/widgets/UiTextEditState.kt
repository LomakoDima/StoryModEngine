package com.dimalab.storymodengine.client.ui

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

/** Which text a field lets through; checked against the whole result of every edit, so a paste cannot sneak past it. */
enum class UiTextFilter {
    ANY,

    /** An optional leading minus, then digits. */
    INTEGER,

    /** An optional leading minus, digits and one decimal point. */
    DECIMAL;

    fun accepts(text: String): Boolean = when (this) {
        ANY -> true
        INTEGER -> text.isEmpty() || text == "-" || INTEGER_PATTERN.matches(text)
        DECIMAL -> text.isEmpty() || DECIMAL_PATTERN.matches(text)
    }
}

private val INTEGER_PATTERN = Regex("-?\\d+")
private val DECIMAL_PATTERN = Regex("-?\\d*\\.?\\d*")

/** One laid-out line: the text from [start] until [end]. A wrap's dropped space or a newline sits between one line's end and the next one's start. */
data class UiTextLine(val start: Int, val end: Int)

/**
 * Everything a TextField keeps between frames: its caret and selection, undo history, scroll position and the lines it
 * was last laid out into. The value itself belongs to the caller — edits are reported through `onValueChange` and the
 * field shows whatever value comes back.
 *
 * Edits build on [text], which is the last composed value plus any edit reported since, so several keys handled before
 * the caller recomposes do not overwrite each other. At the next layout a composed value that differs from the last one
 * reported is the caller's decision — a refusal or a rewrite — and is adopted as it is ([reconcile]).
 *
 * Line breaking comes from vanilla's own `StringSplitter.splitLines`, the one `MultilineTextField` uses, so wrapped lines
 * carry their exact index ranges into the text.
 */
class UiTextEditState {

    // ---- configuration, written by TextField on every composition ----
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

    // ---- editing ----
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

    // ---- layout ----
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

    // ---- pointer selection ----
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

    /** What is drawn and measured: the text, or one `*` per character for a password. */
    internal fun shown(): String = if (password) "*".repeat(text.length) else text

    /** Adopts the composed value when it is not the one this state last reported. */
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

    // ---- edits ----

    /** Replaces the text with [next] and reports it; false when the filter, the length limit or read-only refuses it. */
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
        // Typing within a short window is one undo step, the way text editors group it.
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

    /** Inserts [raw] over the selection, keeping only characters chat allows — plus newlines in a multi-line field. */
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
        // Taken even when the filter refuses it: the character was meant for this field and must not act elsewhere.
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

    // ---- caret movement ----

    private fun moveCaret(target: Int, extend: Boolean) {
        caret = target.coerceIn(0, text.length)
        if (!extend) {
            anchor = caret
        }
        preferredX = null
        lastTypedAt = Long.MIN_VALUE
        touch()
    }

    private fun select(from: Int, to: Int) {
        anchor = from.coerceIn(0, text.length)
        caret = to.coerceIn(0, text.length)
        preferredX = null
        lastTypedAt = Long.MIN_VALUE
        touch()
    }

    /** Keeps the horizontal position of the first vertical move, so passing a short line does not drag the caret left. */
    private fun moveVertically(delta: Int, extend: Boolean) {
        val font = Minecraft.getInstance().font
        val line = lineOf(caret)
        val x = preferredX ?: widthBetween(font, lines[line].start, caret)
        val targetLine = line + delta
        val index = when {
            targetLine < 0 -> 0
            targetLine > lines.lastIndex -> text.length
            else -> indexInLine(font, targetLine, x)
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

    // ---- pointer ----

    /** A press at screen point ([screenX], [screenY]): places the caret, or selects a word (double) or a line (triple). */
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

    /** Extends the selection to the pointer — by whole words after a double click. */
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

    /** Scrolls a multi-line field by three lines a notch; false when there is nowhere to go, so the wheel passes on. */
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

    /** The text index nearest a screen point, through the edit node's transform. */
    private fun indexAt(screenX: Float, screenY: Float): Int {
        val owner = node ?: return caret
        val local = UiTransforms.toLocal(owner, screenX, screenY, scratch) ?: return caret
        val x = local.x - owner.layoutRect.x + scrollX
        val y = local.y - owner.layoutRect.y + scrollY
        val lineIndex = if (singleLine) 0 else floor(y / lineHeight).toInt().coerceIn(0, lines.lastIndex)
        return indexInLine(Minecraft.getInstance().font, lineIndex, x)
    }

    /** The boundary nearest [x] (in GUI units from the line's start) on line [lineIndex]. */
    private fun indexInLine(font: Font, lineIndex: Int, x: Float): Int {
        val line = lines[lineIndex]
        val segment = shown().substring(line.start, line.end)
        val units = x / scale
        if (units <= 0f || segment.isEmpty()) {
            return line.start
        }
        val before = font.splitter.plainIndexAtWidth(segment, floor(units).toInt(), Style.EMPTY).coerceIn(0, segment.length)
        if (before < segment.length) {
            // Past the middle of the character the pointer is on, the boundary after it is nearer.
            val left = font.width(segment.substring(0, before))
            val right = font.width(segment.substring(0, before + 1))
            if (units - left > right - units) {
                return line.start + before + 1
            }
        }
        return line.start + before
    }

    /** The line an index is drawn on; an index shared by a line's end and the next one's start belongs to the later line. */
    internal fun lineOf(index: Int): Int {
        var result = 0
        for (i in lines.indices) {
            if (lines[i].start <= index) result = i else break
        }
        return result
    }

    internal fun widthBetween(font: Font, start: Int, end: Int): Float {
        val shown = shown()
        val from = start.coerceIn(0, shown.length)
        val to = end.coerceIn(from, shown.length)
        return font.width(shown.substring(from, to)) * scale
    }

    // ---- layout ----

    /**
     * Lays the text out for a width of [maxWidth] and returns the size it wants: one line for a single-line field, or the
     * wrapped lines up to [maxLines] for a multi-line one (more lines scroll).
     */
    internal fun layout(owner: UiNode, font: Font, style: UiComputedStyle, maxWidth: Float): FloatArray {
        node = owner
        reconcile()
        scale = ((style.fontSize ?: font.lineHeight.toFloat()) / font.lineHeight).coerceAtLeast(0.01f)
        lineHeight = font.lineHeight * scale
        val shown = shown()
        if (singleLine) {
            lines = listOf(UiTextLine(0, text.length))
            contentWidth = font.width(shown) * scale
        } else {
            val result = ArrayList<UiTextLine>()
            if (text.isNotEmpty()) {
                val wrapWidth = if (maxWidth.isFinite()) floor((maxWidth - CARET_WIDTH) / scale).toInt().coerceAtLeast(1) else Int.MAX_VALUE
                font.splitter.splitLines(shown, wrapWidth, Style.EMPTY, false) { _, start, end -> result += UiTextLine(start, end) }
            }
            // Vanilla's splitter gives no line after a trailing newline, but the caret has to be able to sit there.
            if (result.isEmpty() || text.endsWith('\n')) {
                result += UiTextLine(text.length, text.length)
            }
            lines = result
            contentWidth = result.maxOf { font.width(shown.substring(it.start, it.end)) } * scale
        }
        val width = if (maxWidth.isFinite()) maxWidth else contentWidth + CARET_WIDTH
        val visibleLines = if (singleLine) 1 else lines.size.coerceIn(1, maxLines.coerceAtLeast(1))
        return floatArrayOf(width, visibleLines * lineHeight)
    }

    /** Records the final size and scrolls just enough to keep the caret in view after it moved. */
    internal fun setViewport(width: Float, height: Float) {
        viewportWidth = width
        viewportHeight = height
        if (revealCaret) {
            revealCaret = false
            val font = Minecraft.getInstance().font
            val line = lineOf(caret)
            val caretX = widthBetween(font, lines[line].start, caret)
            val caretY = line * lineHeight
            if (caretX < scrollX) scrollX = caretX
            if (caretX + CARET_WIDTH > scrollX + width) scrollX = caretX + CARET_WIDTH - width
            if (caretY < scrollY) scrollY = caretY
            if (caretY + lineHeight > scrollY + height) scrollY = caretY + lineHeight - height
        }
        scrollX = scrollX.coerceIn(0f, max(0f, contentWidth + CARET_WIDTH - width))
        scrollY = scrollY.coerceIn(0f, max(0f, lines.size * lineHeight - height))
    }

    /** Whether the caret is in the lit half of its blink; it stays lit right after it moves. */
    internal fun caretLit(nowNanos: Long): Boolean = ((nowNanos - caretChangedAt) / BLINK_NANOS) % 2L == 0L

    private companion object {
        const val MERGE_WINDOW_NANOS = 600_000_000L
        const val HISTORY_LIMIT = 100
        const val BLINK_NANOS = 530_000_000L
        const val CARET_WIDTH = 1f
    }
}
