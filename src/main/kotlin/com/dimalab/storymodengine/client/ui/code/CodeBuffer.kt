package com.dimalab.storymodengine.client.ui.code

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.lwjgl.glfw.GLFW

data class CodePos(val line: Int, val col: Int) : Comparable<CodePos> {
    override fun compareTo(other: CodePos): Int = if (line != other.line) line.compareTo(other.line) else col.compareTo(other.col)
}

class CodeBuffer {

    private val lines = ArrayList<String>().apply { add("") }

    var caretLine = 0
        private set
    var caretCol = 0
        private set
    var anchorLine = 0
        private set
    var anchorCol = 0
        private set
    private var preferredCol = -1

    var version by mutableStateOf(0)
        private set
    var textVersion = 0
        private set
    var lastEditMillis = 0L
        private set
    var lastActivityMillis = 0L
        private set

    var onChange: (() -> Unit)? = null
    var clipboardGet: () -> String = { "" }
    var clipboardSet: (String) -> Unit = {}
    var indentUnit = 4

    private enum class EditKind { TYPE, DELETE, OTHER }

    private class Snapshot(val lines: List<String>, val caret: CodePos, val anchor: CodePos)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var lastKind: EditKind? = null
    private var lastEditLine = -1

    val lineCount: Int get() = lines.size
    val length: Int get() = lines.sumOf { it.length } + lines.size - 1
    val caret: CodePos get() = CodePos(caretLine, caretCol)
    val anchor: CodePos get() = CodePos(anchorLine, anchorCol)
    val hasSelection: Boolean get() = caretLine != anchorLine || caretCol != anchorCol
    val selectionStart: CodePos get() = minOf(caret, anchor)
    val selectionEnd: CodePos get() = maxOf(caret, anchor)
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun line(index: Int): String = lines[index]

    fun text(): String = lines.joinToString("\n")

    fun reset(text: String) {
        lines.clear()
        lines.addAll(text.split('\n'))
        caretLine = 0
        caretCol = 0
        anchorLine = 0
        anchorCol = 0
        preferredCol = -1
        undoStack.clear()
        redoStack.clear()
        lastKind = null
        textVersion++
        bump()
    }

    fun selectedText(): String = textBetween(selectionStart, selectionEnd)

    fun textBetween(from: CodePos, to: CodePos): String {
        if (from.line == to.line) return lines[from.line].substring(from.col, to.col)
        val out = StringBuilder(lines[from.line].substring(from.col))
        for (index in from.line + 1 until to.line) out.append('\n').append(lines[index])
        out.append('\n').append(lines[to.line].substring(0, to.col))
        return out.toString()
    }

    private fun clamp(pos: CodePos): CodePos {
        val line = pos.line.coerceIn(0, lines.size - 1)
        return CodePos(line, pos.col.coerceIn(0, lines[line].length))
    }

    fun moveTo(line: Int, col: Int, extend: Boolean = false) {
        val pos = clamp(CodePos(line, col))
        caretLine = pos.line
        caretCol = pos.col
        if (!extend) {
            anchorLine = caretLine
            anchorCol = caretCol
        }
        preferredCol = -1
        bump()
    }

    fun select(from: CodePos, to: CodePos) {
        val a = clamp(from)
        val c = clamp(to)
        anchorLine = a.line
        anchorCol = a.col
        caretLine = c.line
        caretCol = c.col
        preferredCol = -1
        bump()
    }

    fun selectAll() = select(CodePos(0, 0), CodePos(lines.size - 1, lines.last().length))

    fun selectWordAt(line: Int, col: Int) {
        val pos = clamp(CodePos(line, col))
        val text = lines[pos.line]
        if (text.isEmpty()) {
            moveTo(pos.line, 0)
            return
        }
        val probe = if (pos.col < text.length) pos.col else pos.col - 1
        val kind = charClass(text[probe])
        var start = probe
        var end = probe + 1
        while (start > 0 && charClass(text[start - 1]) == kind) start--
        while (end < text.length && charClass(text[end]) == kind) end++
        select(CodePos(pos.line, start), CodePos(pos.line, end))
    }

    fun selectLine(line: Int) {
        val index = line.coerceIn(0, lines.size - 1)
        if (index + 1 < lines.size) select(CodePos(index, 0), CodePos(index + 1, 0)) else select(CodePos(index, 0), CodePos(index, lines[index].length))
    }

    private fun bump() {
        lastActivityMillis = System.currentTimeMillis()
        version++
    }

    private fun snapshot(): Snapshot = Snapshot(ArrayList(lines), caret, anchor)

    private fun restore(snapshot: Snapshot) {
        lines.clear()
        lines.addAll(snapshot.lines)
        caretLine = snapshot.caret.line
        caretCol = snapshot.caret.col
        anchorLine = snapshot.anchor.line
        anchorCol = snapshot.anchor.col
        preferredCol = -1
    }

    private fun record(kind: EditKind) {
        val now = System.currentTimeMillis()
        val merge = kind != EditKind.OTHER && kind == lastKind && now - lastEditMillis < GROUP_MILLIS &&
            caretLine == lastEditLine && !hasSelection
        if (!merge) {
            undoStack.addLast(snapshot())
            while (undoStack.size > UNDO_LIMIT) undoStack.removeFirst()
        }
        redoStack.clear()
        lastKind = kind
        lastEditMillis = now
    }

    private inline fun edit(kind: EditKind, block: () -> Unit) {
        record(kind)
        block()
        lastEditLine = caretLine
        preferredCol = -1
        textVersion++
        bump()
        onChange?.invoke()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snapshot())
        restore(previous)
        afterHistory()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snapshot())
        restore(next)
        afterHistory()
    }

    private fun afterHistory() {
        lastKind = null
        lastEditMillis = System.currentTimeMillis()
        textVersion++
        bump()
        onChange?.invoke()
    }

    private fun replaceRange(start: CodePos, end: CodePos, text: String): CodePos {
        val prefix = lines[start.line].substring(0, start.col)
        val suffix = lines[end.line].substring(end.col)
        for (index in end.line downTo start.line + 1) lines.removeAt(index)
        val parts = text.split('\n')
        if (parts.size == 1) {
            lines[start.line] = prefix + parts[0] + suffix
            return CodePos(start.line, prefix.length + parts[0].length)
        }
        lines[start.line] = prefix + parts[0]
        for (index in 1 until parts.size - 1) lines.add(start.line + index, parts[index])
        lines.add(start.line + parts.size - 1, parts.last() + suffix)
        return CodePos(start.line + parts.size - 1, parts.last().length)
    }

    private fun place(pos: CodePos) {
        caretLine = pos.line
        caretCol = pos.col
        anchorLine = pos.line
        anchorCol = pos.col
    }

    fun insert(text: String, typed: Boolean = false) {
        val clean = text.replace("\r\n", "\n").replace('\r', '\n').replace("\t", " ".repeat(indentUnit))
        edit(if (typed) EditKind.TYPE else EditKind.OTHER) {
            place(replaceRange(selectionStart, selectionEnd, clean))
        }
    }

    fun insertSnippet(from: CodePos, to: CodePos, snippet: String) {
        val start = clamp(from)
        val end = clamp(to)
        val indent = " ".repeat(indentOf(lines[start.line]))
        val parts = snippet.replace("\t", " ".repeat(indentUnit)).split('\n')
        val text = parts.mapIndexed { index, part -> if (index == 0 || part.isEmpty()) part else indent + part }.joinToString("\n")
        val marker = text.indexOf(CARET_MARKER)
        val clean = text.replace(CARET_MARKER, "")
        edit(EditKind.OTHER) {
            val after = replaceRange(start, end, clean)
            if (marker < 0) {
                place(after)
            } else {
                val head = clean.substring(0, marker)
                val newlines = head.count { it == '\n' }
                val col = if (newlines == 0) start.col + head.length else head.length - head.lastIndexOf('\n') - 1
                place(CodePos(start.line + newlines, col))
            }
        }
    }

    fun replaceMany(edits: List<Triple<CodePos, CodePos, String>>) {
        if (edits.isEmpty()) return
        val ordered = edits.sortedByDescending { it.first }
        edit(EditKind.OTHER) {
            for ((from, to, text) in ordered) replaceRange(from, to, text)
            place(clamp(CodePos(caretLine, caretCol)))
        }
    }

    private fun deleteRange(from: CodePos, to: CodePos, kind: EditKind) {
        if (from == to) return
        edit(kind) { place(replaceRange(from, to, "")) }
    }

    fun deleteSelection() {
        if (hasSelection) deleteRange(selectionStart, selectionEnd, EditKind.OTHER)
    }

    private fun charAt(pos: CodePos): Char? = lines[pos.line].getOrNull(pos.col)

    private fun charBefore(pos: CodePos): Char? = if (pos.col > 0) lines[pos.line][pos.col - 1] else null

    fun charTyped(c: Char) {
        if (c < ' ' || c == '\u007f') return
        val next = charAt(caret)
        val previous = charBefore(caret)
        if (!hasSelection && (c == ')' || c == '}' || c == '"') && next == c) {
            moveTo(caretLine, caretCol + 1)
            return
        }
        if (hasSelection && (c == '(' || c == '"' || c == '{')) {
            val start = selectionStart
            val end = selectionEnd
            val close = closer(c)
            if (start.line == end.line) {
                edit(EditKind.OTHER) {
                    val inner = textBetween(start, end)
                    replaceRange(start, end, "$c$inner$close")
                    select(CodePos(start.line, start.col + 1), CodePos(end.line, end.col + 1))
                }
                return
            }
        }
        if (c == '}' && !hasSelection && lines[caretLine].substring(0, caretCol).isBlank()) {
            val target = matchingIndent(caretLine) ?: (indentOf(lines[caretLine]) - indentUnit).coerceAtLeast(0)
            edit(EditKind.TYPE) {
                val rest = lines[caretLine].substring(caretCol)
                lines[caretLine] = " ".repeat(target) + "}" + rest
                place(CodePos(caretLine, target + 1))
            }
            return
        }
        val pairable = next == null || next.isWhitespace() || next == ')' || next == '}'
        when {
            c == '(' && pairable && !hasSelection -> insertPair("(", ")")
            c == '{' && pairable && !hasSelection -> insertPair("{", "}")
            c == '"' && pairable && !hasSelection && (previous == null || !(previous.isLetterOrDigit() || previous == '_' || previous == '"')) -> insertPair("\"", "\"")
            else -> insert(c.toString(), typed = true)
        }
    }

    private fun closer(c: Char): Char = when (c) {
        '(' -> ')'
        '{' -> '}'
        else -> c
    }

    private fun insertPair(open: String, close: String) {
        edit(EditKind.TYPE) {
            val end = replaceRange(caret, caret, open + close)
            place(CodePos(end.line, end.col - close.length))
        }
    }

    fun newline() {
        val line = lines[caretLine]
        val head = if (hasSelection) lines[selectionStart.line].substring(0, selectionStart.col) else line.substring(0, caretCol)
        val indent = " ".repeat(minOf(indentOf(line), head.length))
        val before = head.trimEnd().lastOrNull()
        val after = if (hasSelection) charAt(selectionEnd) else charAt(caret)
        val opens = before == '{' || before == '('
        edit(EditKind.OTHER) {
            val start = selectionStart
            val end = selectionEnd
            if (opens) {
                val inner = indent + " ".repeat(indentUnit)
                if ((before == '{' && after == '}') || (before == '(' && after == ')')) {
                    replaceRange(start, end, "\n$inner\n$indent")
                    place(CodePos(start.line + 1, inner.length))
                } else {
                    place(replaceRange(start, end, "\n$inner"))
                }
            } else {
                place(replaceRange(start, end, "\n$indent"))
            }
        }
    }

    fun backspace(word: Boolean = false) {
        if (hasSelection) {
            deleteSelection()
            return
        }
        if (caretCol == 0) {
            if (caretLine == 0) return
            deleteRange(CodePos(caretLine - 1, lines[caretLine - 1].length), caret, EditKind.DELETE)
            return
        }
        val line = lines[caretLine]
        val before = line.substring(0, caretCol)
        val from = when {
            word -> wordLeft(caret).col.coerceAtMost(caretCol - 1)
            before.isBlank() -> ((caretCol - 1) / indentUnit) * indentUnit
            else -> caretCol - 1
        }
        val previous = line[caretCol - 1]
        val next = line.getOrNull(caretCol)
        val pair = !word && ((previous == '(' && next == ')') || (previous == '{' && next == '}') || (previous == '"' && next == '"'))
        deleteRange(CodePos(caretLine, from), CodePos(caretLine, if (pair) caretCol + 1 else caretCol), EditKind.DELETE)
    }

    fun deleteForward(word: Boolean = false) {
        if (hasSelection) {
            deleteSelection()
            return
        }
        val line = lines[caretLine]
        if (caretCol >= line.length) {
            if (caretLine + 1 >= lines.size) return
            deleteRange(caret, CodePos(caretLine + 1, 0), EditKind.DELETE)
            return
        }
        val to = if (word) wordRight(caret).col.coerceAtLeast(caretCol + 1) else caretCol + 1
        deleteRange(caret, CodePos(caretLine, to), EditKind.DELETE)
    }

    private fun selectedLines(): IntRange {
        val start = selectionStart
        val end = selectionEnd
        val last = if (end.line > start.line && end.col == 0) end.line - 1 else end.line
        return start.line..last
    }

    fun indent() {
        if (hasSelection && selectionStart.line != selectionEnd.line) {
            shiftLines(selectedLines(), indentUnit)
            return
        }
        val spaces = indentUnit - (selectionStart.col % indentUnit)
        insert(" ".repeat(spaces), typed = true)
    }

    fun outdent() = shiftLines(selectedLines(), -indentUnit)

    private fun shiftLines(range: IntRange, delta: Int) {
        val changes = IntArray(lines.size)
        var any = false
        for (index in range) {
            val text = lines[index]
            val change = if (delta > 0) {
                if (text.isBlank()) 0 else delta
            } else {
                -minOf(indentOf(text), -delta)
            }
            changes[index] = change
            if (change != 0) any = true
        }
        if (!any) return
        edit(EditKind.OTHER) {
            for (index in range) {
                val change = changes[index]
                if (change > 0) lines[index] = " ".repeat(change) + lines[index]
                if (change < 0) lines[index] = lines[index].substring(-change)
            }
            if (caretLine in range) caretCol = (caretCol + changes[caretLine]).coerceIn(0, lines[caretLine].length)
            if (anchorLine in range) anchorCol = (anchorCol + changes[anchorLine]).coerceIn(0, lines[anchorLine].length)
        }
    }

    fun toggleComment() {
        val range = selectedLines()
        val content = range.filter { lines[it].isNotBlank() }
        if (content.isEmpty()) return
        val commented = content.all { lines[it].trimStart().startsWith("//") }
        val column = content.minOf { indentOf(lines[it]) }
        edit(EditKind.OTHER) {
            for (index in content) {
                val text = lines[index]
                val change: Int
                val at: Int
                if (commented) {
                    at = indentOf(text)
                    val removed = if (text.startsWith("// ", at)) 3 else 2
                    lines[index] = text.substring(0, at) + text.substring(at + removed)
                    change = -removed
                } else {
                    at = column
                    lines[index] = text.substring(0, at) + "// " + text.substring(at)
                    change = 3
                }
                if (caretLine == index && caretCol >= at) caretCol = (caretCol + change).coerceIn(at, lines[index].length)
                if (anchorLine == index && anchorCol >= at) anchorCol = (anchorCol + change).coerceIn(at, lines[index].length)
            }
        }
    }

    fun duplicateLines() {
        val range = selectedLines()
        val block = range.map { lines[it] }
        val size = block.size
        edit(EditKind.OTHER) {
            lines.addAll(range.last + 1, block)
            caretLine += size
            anchorLine += size
        }
    }

    fun moveLines(down: Boolean) {
        val range = selectedLines()
        if (down && range.last + 1 >= lines.size) return
        if (!down && range.first == 0) return
        edit(EditKind.OTHER) {
            if (down) {
                val moved = lines.removeAt(range.last + 1)
                lines.add(range.first, moved)
                caretLine++
                anchorLine++
            } else {
                val moved = lines.removeAt(range.first - 1)
                lines.add(range.last, moved)
                caretLine--
                anchorLine--
            }
        }
    }

    fun copy(): Boolean {
        if (hasSelection) {
            clipboardSet(selectedText())
            return true
        }
        clipboardSet(lines[caretLine] + "\n")
        return true
    }

    fun cut() {
        if (hasSelection) {
            clipboardSet(selectedText())
            deleteSelection()
            return
        }
        clipboardSet(lines[caretLine] + "\n")
        val from = if (caretLine + 1 < lines.size) CodePos(caretLine, 0) else if (caretLine > 0) CodePos(caretLine - 1, lines[caretLine - 1].length) else CodePos(0, 0)
        val to = if (caretLine + 1 < lines.size) CodePos(caretLine + 1, 0) else CodePos(caretLine, lines[caretLine].length)
        deleteRange(from, to, EditKind.OTHER)
    }

    fun paste() {
        val text = clipboardGet()
        if (text.isEmpty()) return
        if (!hasSelection && text.endsWith("\n") && text.indexOf('\n') == text.length - 1) {
            val col = caretCol
            edit(EditKind.OTHER) {
                replaceRange(CodePos(caretLine, 0), CodePos(caretLine, 0), text)
                place(CodePos(caretLine + 1, col))
            }
            return
        }
        insert(text)
    }

    private fun charClass(c: Char): Int = when {
        c.isLetterOrDigit() || c == '_' -> 0
        c.isWhitespace() -> 1
        else -> 2
    }

    fun wordLeft(pos: CodePos): CodePos {
        if (pos.col == 0) return if (pos.line > 0) CodePos(pos.line - 1, lines[pos.line - 1].length) else pos
        val text = lines[pos.line]
        var col = pos.col
        while (col > 0 && text[col - 1].isWhitespace()) col--
        if (col == 0) return CodePos(pos.line, 0)
        val kind = charClass(text[col - 1])
        while (col > 0 && charClass(text[col - 1]) == kind) col--
        return CodePos(pos.line, col)
    }

    fun wordRight(pos: CodePos): CodePos {
        val text = lines[pos.line]
        if (pos.col >= text.length) return if (pos.line + 1 < lines.size) CodePos(pos.line + 1, 0) else pos
        var col = pos.col
        val kind = charClass(text[col])
        while (col < text.length && charClass(text[col]) == kind) col++
        while (col < text.length && text[col].isWhitespace()) col++
        return CodePos(pos.line, col)
    }

    private fun moveCaret(target: CodePos, extend: Boolean, keepPreferred: Boolean = false) {
        val saved = preferredCol
        moveTo(target.line, target.col, extend)
        if (keepPreferred) preferredCol = saved
    }

    fun moveHorizontal(delta: Int, word: Boolean, extend: Boolean) {
        if (hasSelection && !extend && !word) {
            val target = if (delta < 0) selectionStart else selectionEnd
            moveCaret(target, false)
            return
        }
        val target = when {
            word && delta < 0 -> wordLeft(caret)
            word -> wordRight(caret)
            delta < 0 -> if (caretCol > 0) CodePos(caretLine, caretCol - 1) else if (caretLine > 0) CodePos(caretLine - 1, lines[caretLine - 1].length) else caret
            else -> if (caretCol < lines[caretLine].length) CodePos(caretLine, caretCol + 1) else if (caretLine + 1 < lines.size) CodePos(caretLine + 1, 0) else caret
        }
        moveCaret(target, extend)
    }

    fun moveVertical(delta: Int, extend: Boolean) {
        if (preferredCol < 0) preferredCol = caretCol
        val line = caretLine + delta
        val target = when {
            line < 0 -> CodePos(0, 0)
            line >= lines.size -> CodePos(lines.size - 1, lines.last().length)
            else -> CodePos(line, minOf(preferredCol, lines[line].length))
        }
        val keep = line in 0 until lines.size
        val saved = preferredCol
        moveTo(target.line, target.col, extend)
        if (keep) preferredCol = saved
    }

    fun home(extend: Boolean) {
        val first = indentOf(lines[caretLine])
        moveCaret(CodePos(caretLine, if (caretCol == first) 0 else first), extend)
    }

    fun end(extend: Boolean) = moveCaret(CodePos(caretLine, lines[caretLine].length), extend)

    fun keyPressed(key: Int, shift: Boolean, control: Boolean, alt: Boolean, pageLines: Int): Boolean {
        if (control) {
            when (key) {
                GLFW.GLFW_KEY_A -> selectAll()
                GLFW.GLFW_KEY_C -> copy()
                GLFW.GLFW_KEY_X -> cut()
                GLFW.GLFW_KEY_V -> paste()
                GLFW.GLFW_KEY_Z -> if (shift) redo() else undo()
                GLFW.GLFW_KEY_Y -> redo()
                GLFW.GLFW_KEY_D -> duplicateLines()
                GLFW.GLFW_KEY_SLASH -> toggleComment()
                GLFW.GLFW_KEY_LEFT -> moveHorizontal(-1, true, shift)
                GLFW.GLFW_KEY_RIGHT -> moveHorizontal(1, true, shift)
                GLFW.GLFW_KEY_HOME -> moveCaret(CodePos(0, 0), shift)
                GLFW.GLFW_KEY_END -> moveCaret(CodePos(lines.size - 1, lines.last().length), shift)
                GLFW.GLFW_KEY_BACKSPACE -> backspace(true)
                GLFW.GLFW_KEY_DELETE -> deleteForward(true)
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    moveCaret(CodePos(caretLine, lines[caretLine].length), false)
                    newline()
                }
                else -> return false
            }
            return true
        }
        if (alt) {
            when (key) {
                GLFW.GLFW_KEY_UP -> moveLines(false)
                GLFW.GLFW_KEY_DOWN -> moveLines(true)
                else -> return false
            }
            return true
        }
        when (key) {
            GLFW.GLFW_KEY_LEFT -> moveHorizontal(-1, false, shift)
            GLFW.GLFW_KEY_RIGHT -> moveHorizontal(1, false, shift)
            GLFW.GLFW_KEY_UP -> moveVertical(-1, shift)
            GLFW.GLFW_KEY_DOWN -> moveVertical(1, shift)
            GLFW.GLFW_KEY_PAGE_UP -> moveVertical(-pageLines.coerceAtLeast(1), shift)
            GLFW.GLFW_KEY_PAGE_DOWN -> moveVertical(pageLines.coerceAtLeast(1), shift)
            GLFW.GLFW_KEY_HOME -> home(shift)
            GLFW.GLFW_KEY_END -> end(shift)
            GLFW.GLFW_KEY_BACKSPACE -> backspace()
            GLFW.GLFW_KEY_DELETE -> deleteForward()
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> newline()
            GLFW.GLFW_KEY_TAB -> if (shift) outdent() else indent()
            else -> return false
        }
        return true
    }

    private fun matchingIndent(line: Int): Int? {
        var depth = 0
        for (index in line - 1 downTo 0) {
            val text = stripCode(lines[index])
            for (i in text.indices.reversed()) {
                when (text[i]) {
                    '}' -> depth++
                    '{' -> if (depth == 0) return indentOf(lines[index]) else depth--
                }
            }
        }
        return null
    }

    fun matchBracket(pos: CodePos): Pair<CodePos, CodePos>? {
        val line = lines[pos.line]
        val candidates = listOf(pos.col, pos.col - 1)
        for (col in candidates) {
            val c = line.getOrNull(col) ?: continue
            if (c !in "(){}") continue
            if (inStringOrComment(pos.line, col)) continue
            val open = c == '(' || c == '{'
            val match = if (open) scanForward(pos.line, col, c, if (c == '(') ')' else '}') else scanBackward(pos.line, col, c, if (c == ')') '(' else '{')
            return CodePos(pos.line, col) to (match ?: return null)
        }
        return null
    }

    private fun scanForward(line: Int, col: Int, open: Char, close: Char): CodePos? {
        var depth = 0
        for (index in line until minOf(lines.size, line + SCAN_LINES)) {
            val text = stripCode(lines[index])
            val from = if (index == line) col else 0
            for (i in from until text.length) {
                if (text[i] == open) depth++
                if (text[i] == close) {
                    depth--
                    if (depth == 0) return CodePos(index, i)
                }
            }
        }
        return null
    }

    private fun scanBackward(line: Int, col: Int, close: Char, open: Char): CodePos? {
        var depth = 0
        for (index in line downTo maxOf(0, line - SCAN_LINES)) {
            val text = stripCode(lines[index])
            val from = if (index == line) col else text.length - 1
            for (i in from downTo 0) {
                if (text[i] == close) depth++
                if (text[i] == open) {
                    depth--
                    if (depth == 0) return CodePos(index, i)
                }
            }
        }
        return null
    }

    private fun inStringOrComment(line: Int, col: Int): Boolean = stripCode(lines[line]).getOrNull(col) == ' ' && lines[line][col] != ' '

    companion object {
        private const val GROUP_MILLIS = 1000L
        private const val UNDO_LIMIT = 500
        private const val SCAN_LINES = 2000
        const val CARET_MARKER = "${'$'}0"

        fun indentOf(text: String): Int {
            var count = 0
            while (count < text.length && text[count] == ' ') count++
            return count
        }

        fun stripCode(text: String): String {
            val out = CharArray(text.length) { ' ' }
            var i = 0
            var inString = false
            while (i < text.length) {
                val c = text[i]
                if (inString) {
                    if (c == '\\') {
                        i += 2
                        continue
                    }
                    if (c == '"') inString = false
                    i++
                    continue
                }
                if (c == '"') {
                    inString = true
                    i++
                    continue
                }
                if (c == '/' && text.getOrNull(i + 1) == '/') break
                out[i] = c
                i++
            }
            return String(out)
        }
    }
}
