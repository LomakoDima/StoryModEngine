package com.dimalab.storymodengine.client.ui.code

enum class CodeStyle(val color: Int) {
    PLAIN(0xFFD4D4D4.toInt()),
    KEYWORD(0xFF569CD6.toInt()),
    CONTROL(0xFFC586C0.toInt()),
    DECLARATION(0xFF4EC9B0.toInt()),
    SPEAKER(0xFFE5C07B.toInt()),
    COMMAND(0xFFDCDCAA.toInt()),
    VARIABLE(0xFF9CDCFE.toInt()),
    RESOURCE(0xFFD7BA7D.toInt()),
    STRING(0xFFCE9178.toInt()),
    ESCAPE(0xFFD7BA7D.toInt()),
    NUMBER(0xFFB5CEA8.toInt()),
    DURATION(0xFF8FD3A8.toInt()),
    BOOLEAN(0xFF569CD6.toInt()),
    OPERATOR(0xFFB4B4B4.toInt()),
    BRACE(0xFFE8C46A.toInt()),
    COMMENT(0xFF6A9955.toInt()),
}

class CodeSpan(val start: Int, val end: Int, val style: CodeStyle)

class HighlightedLine(val spans: List<CodeSpan>, val endState: Int)

object SmeHighlighter {

    const val NORMAL = 0
    const val BLOCK_COMMENT = 1

    val KEYWORDS: Set<String> = setOf(
        "and", "any", "at", "attribute", "behavior", "block", "blocks", "call", "category", "choice", "cinematic",
        "collect", "command", "container", "count", "currency", "description", "dialogue", "distance", "entities",
        "entity", "event", "find_entity", "follow", "gate", "gives", "here", "hostile", "include", "interact",
        "inventory", "item", "kill", "living", "model", "npc", "objective", "offer", "passive", "per_player",
        "persistent", "play", "player", "pos", "prerequisite", "price", "quest", "raycast", "reward", "rows", "set",
        "shared", "shop", "skin", "start", "stationary", "story", "talk_to", "time", "title", "trade", "trigger",
        "unlock_quest", "uses", "var", "x", "xp", "y", "yaw", "z", "sequence", "enters", "onInteract", "onShiftInteract",
        "cooldown", "tick", "onUse", "onHit", "onMine", "onEat", "onTick",
        "on", "self", "target", "attacker", "world",
    )

    val CONTEXT: Set<String> = setOf("self", "player", "target", "attacker", "item", "world")

    val CONTROL: Set<String> = setOf(
        "if", "else", "elseif", "when", "run", "once", "repeat", "end", "return", "jump", "wait", "node",
        "let", "while", "await", "until", "or", "not",
    )

    private val DECLARES: Set<String> = setOf("story", "trigger", "dialogue", "quest", "sequence", "node", "var", "jump")

    private val REFERENCES: Set<String> = setOf("dialogue", "quest", "cinematic", "sequence", "unlock_quest", "call")

    fun highlight(text: String, state: Int): HighlightedLine {
        val spans = ArrayList<CodeSpan>()
        var i = 0
        var current = state
        val length = text.length
        if (current == BLOCK_COMMENT) {
            val close = text.indexOf("*/")
            if (close < 0) {
                if (length > 0) spans += CodeSpan(0, length, CodeStyle.COMMENT)
                return HighlightedLine(spans, BLOCK_COMMENT)
            }
            spans += CodeSpan(0, close + 2, CodeStyle.COMMENT)
            i = close + 2
            current = NORMAL
        }
        var previousWord: String? = null
        var beforePrevious: String? = null
        var firstToken = true
        while (i < length) {
            val c = text[i]
            if (c.isWhitespace()) {
                i++
                continue
            }
            if (c == '/' && text.getOrNull(i + 1) == '/') {
                spans += CodeSpan(i, length, CodeStyle.COMMENT)
                break
            }
            if (c == '/' && text.getOrNull(i + 1) == '*') {
                val close = text.indexOf("*/", i + 2)
                if (close < 0) {
                    spans += CodeSpan(i, length, CodeStyle.COMMENT)
                    return HighlightedLine(spans, BLOCK_COMMENT)
                }
                spans += CodeSpan(i, close + 2, CodeStyle.COMMENT)
                i = close + 2
                continue
            }
            if (c == '"') {
                i = string(text, i, spans)
                previousWord = null
                firstToken = false
                continue
            }
            if (c.isDigit()) {
                val start = i
                while (i < length && text[i].isDigit()) i++
                if (i + 1 < length && text[i] == '.' && text[i + 1].isDigit()) {
                    i++
                    while (i < length && text[i].isDigit()) i++
                    spans += CodeSpan(start, i, CodeStyle.NUMBER)
                } else if (i < length && text[i] in "stm" && !(i + 1 < length && isIdentPart(text[i + 1]))) {
                    i++
                    spans += CodeSpan(start, i, CodeStyle.DURATION)
                } else {
                    spans += CodeSpan(start, i, CodeStyle.NUMBER)
                }
                previousWord = null
                firstToken = false
                continue
            }
            if (isIdentStart(c)) {
                val start = i
                i++
                while (i < length && isIdentPart(text[i])) i++
                var dotted = false
                while (i + 1 < length && text[i] == '.' && isIdentStart(text[i + 1])) {
                    dotted = true
                    i += 2
                    while (i < length && isIdentPart(text[i])) i++
                }
                var resource = false
                if (!dotted && i + 1 < length && text[i] == ':' && (isIdentStart(text[i + 1]) || text[i + 1].isDigit())) {
                    resource = true
                    i++
                    while (i < length && (isIdentPart(text[i]) || text[i] == ':' || text[i] == '/' ||
                            (text[i] == '.' && i + 1 < length && isIdentPart(text[i + 1])))) i++
                }
                val word = text.substring(start, i)
                val called = i < length && text[i] == '('
                if (dotted) {
                    val firstDot = word.indexOf('.')
                    val lastDot = word.lastIndexOf('.')
                    val head = word.substring(0, firstDot)
                    spans += CodeSpan(start, start + firstDot, if (head in CONTEXT) CodeStyle.KEYWORD else CodeStyle.VARIABLE)
                    if (called) {
                        if (lastDot > firstDot) spans += CodeSpan(start + firstDot, start + lastDot, CodeStyle.VARIABLE)
                        spans += CodeSpan(start + lastDot, start + lastDot + 1, CodeStyle.PLAIN)
                        spans += CodeSpan(start + lastDot + 1, i, CodeStyle.COMMAND)
                    } else {
                        spans += CodeSpan(start + firstDot, i, CodeStyle.VARIABLE)
                    }
                    beforePrevious = previousWord
                    previousWord = word
                    firstToken = false
                    continue
                }
                val style = when {
                    resource -> CodeStyle.RESOURCE
                    dotted -> CodeStyle.VARIABLE
                    word == "true" || word == "false" -> CodeStyle.BOOLEAN
                    firstToken && isSpeaker(text, i) -> CodeStyle.SPEAKER
                    previousWord != null && previousWord in DECLARES && !(previousWord == "dialogue" && beforePrevious == "start") &&
                        word !in KEYWORDS && word !in CONTROL -> CodeStyle.DECLARATION
                    previousWord != null && previousWord in REFERENCES && word !in KEYWORDS && word !in CONTROL -> CodeStyle.DECLARATION
                    word in CONTROL -> CodeStyle.CONTROL
                    called && word !in KEYWORDS -> CodeStyle.COMMAND
                    word in KEYWORDS -> CodeStyle.KEYWORD
                    firstToken && isCommandStart(text, i) -> CodeStyle.COMMAND
                    else -> CodeStyle.PLAIN
                }
                spans += CodeSpan(start, i, style)
                beforePrevious = previousWord
                previousWord = word
                firstToken = false
                continue
            }
            val start = i
            val style = when (c) {
                '{', '}', '(', ')' -> CodeStyle.BRACE
                else -> CodeStyle.OPERATOR
            }
            i++
            if (style == CodeStyle.OPERATOR && i < length && (text[i] == '=' || (c == '&' && text[i] == '&') || (c == '|' && text[i] == '|'))) i++
            spans += CodeSpan(start, i, style)
            if (c != '!' && c != '-') {
                beforePrevious = null
                previousWord = null
            }
            firstToken = false
        }
        return HighlightedLine(spans, NORMAL)
    }

    private fun string(text: String, from: Int, spans: MutableList<CodeSpan>): Int {
        var i = from + 1
        var runStart = from
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                if (i > runStart) spans += CodeSpan(runStart, i, CodeStyle.STRING)
                spans += CodeSpan(i, i + 2, CodeStyle.ESCAPE)
                i += 2
                runStart = i
                continue
            }
            if (c == '"') {
                spans += CodeSpan(runStart, i + 1, CodeStyle.STRING)
                return i + 1
            }
            i++
        }
        if (text.length > runStart) spans += CodeSpan(runStart, text.length, CodeStyle.STRING)
        return text.length
    }

    private fun isSpeaker(text: String, end: Int): Boolean {
        if (end >= text.length || text[end] != ':') return false
        var i = end + 1
        while (i < text.length && text[i] == ' ') i++
        return i < text.length && text[i] == '"'
    }

    private fun isCommandStart(text: String, end: Int): Boolean {
        if (end >= text.length) return true
        val next = text[end]
        return next == ' ' && text.substring(end).isNotBlank() && !text.substring(end).trimStart().startsWith("{")
    }

    private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_'

    private fun isIdentPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    fun tokenEnd(text: String, col: Int): Int {
        if (col >= text.length) return text.length
        val c = text[col]
        if (c == '"') {
            var i = col + 1
            while (i < text.length) {
                if (text[i] == '\\') {
                    i += 2
                    continue
                }
                if (text[i] == '"') return i + 1
                i++
            }
            return text.length
        }
        if (isIdentPart(c)) {
            var i = col
            while (i < text.length && (isIdentPart(text[i]) || text[i] == '.' || text[i] == ':')) i++
            return i
        }
        if (c == '/' && text.getOrNull(col + 1) == '*') return text.length
        return col + 1
    }
}
