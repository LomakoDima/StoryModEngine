package com.dimalab.storymodengine.client.ui.code

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class CompletionKind(val tag: String, val color: Int, val order: Int) {
    SNIPPET("{}", 0xFFB08CE0.toInt(), 0),
    KEYWORD("K", 0xFF569CD6.toInt(), 1),
    VARIABLE("V", 0xFF9CDCFE.toInt(), 2),
    DIALOGUE("D", 0xFF4EC9B0.toInt(), 2),
    NODE("N", 0xFF4EC9B0.toInt(), 2),
    QUEST("Q", 0xFFE5C07B.toInt(), 2),
    TRIGGER("T", 0xFFC586C0.toInt(), 2),
    SEQUENCE("sq", 0xFFC586C0.toInt(), 2),
    CUTSCENE("C", 0xFFE08C6A.toInt(), 2),
    EVENT("E", 0xFFD7BA7D.toInt(), 2),
    ZONE("Z", 0xFF8FD3A8.toInt(), 2),
    NPC("P", 0xFFE5C07B.toInt(), 2),
    SPEAKER("sp", 0xFFE5C07B.toInt(), 2),
    COMMAND("fn", 0xFFDCDCAA.toInt(), 3),
    VALUE("=", 0xFFB5CEA8.toInt(), 3),
    ITEM("I", 0xFFD7BA7D.toInt(), 4),
    ENTITY("M", 0xFFD7BA7D.toInt(), 4),
}

class CompletionItem(
    val label: String,
    val kind: CompletionKind,
    val detail: String = "",
    val insert: String = label,
    val retrigger: Boolean = false,
)

class CompletionRequest(val line: Int, val from: Int, val items: List<CompletionItem>)

fun interface CompletionProvider {
    fun complete(buffer: CodeBuffer, explicit: Boolean, typed: Char?): CompletionRequest?
}

class CompletionSession(val line: Int, val from: Int, private val all: List<CompletionItem>) {

    var items: List<CompletionItem> = all
        private set
    var selected = 0
    var scroll = 0
    var prefix = ""
        private set

    fun filter(prefix: String) {
        this.prefix = prefix
        if (prefix.isEmpty()) {
            items = all
        } else {
            val needle = prefix.lowercase(Locale.ROOT)
            items = all.mapNotNull { item -> score(item.label.lowercase(Locale.ROOT), needle)?.let { item to it } }
                .sortedWith(compareBy<Pair<CompletionItem, Int>>({ it.second }, { it.first.kind.order }, { it.first.label.length }, { it.first.label }))
                .map { it.first }
        }
        selected = 0
        scroll = 0
    }

    val current: CompletionItem? get() = items.getOrNull(selected)

    fun move(delta: Int, visible: Int) {
        if (items.isEmpty()) return
        selected = (selected + delta).let { if (it < 0) if (delta == -1) items.size - 1 else 0 else if (it >= items.size) if (delta == 1) 0 else items.size - 1 else it }
        if (selected < scroll) scroll = selected
        if (selected >= scroll + visible) scroll = selected - visible + 1
    }

    companion object {
        fun score(label: String, needle: String): Int? {
            if (label.startsWith(needle)) return if (label.length == needle.length) 0 else 1
            var index = label.indexOf(needle)
            while (index > 0) {
                val before = label[index - 1]
                if (before == '_' || before == '.' || before == ':' || before == '/') return 2
                index = label.indexOf(needle, index + 1)
            }
            if (acronym(label, needle)) return 3
            if (label.contains(needle)) return 4
            var at = 0
            for (c in needle) {
                at = label.indexOf(c, at)
                if (at < 0) return null
                at++
            }
            return 5
        }

        private fun acronym(label: String, needle: String): Boolean {
            var at = 0
            for (c in needle) {
                var found = -1
                var i = at
                while (i < label.length) {
                    val start = i == 0 || label[i - 1] == '_' || label[i - 1] == '.' || label[i - 1] == ':' || label[i - 1] == '/'
                    if (start && label[i] == c) {
                        found = i
                        break
                    }
                    i++
                }
                if (found < 0) return false
                at = found + 1
            }
            return true
        }
    }
}

class CodeRange(val line: Int, val start: Int, val end: Int)

class CodeSearch {

    var open by mutableStateOf(false)
    var replaceOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var replacement by mutableStateOf("")
    var caseSensitive by mutableStateOf(false)
    var wholeWord by mutableStateOf(false)
    var regex by mutableStateOf(false)
    var focusGeneration by mutableStateOf(0)
    var error: String? = null
        private set

    private var cacheKey = ""
    private var cache: List<CodeRange> = emptyList()

    fun matches(buffer: CodeBuffer): List<CodeRange> {
        val key = "${buffer.textVersion}|$query|$caseSensitive|$wholeWord|$regex"
        if (key == cacheKey) return cache
        cacheKey = key
        cache = compute(buffer)
        return cache
    }

    fun pattern(): Regex? {
        if (query.isEmpty()) return null
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val body = if (regex) query else Regex.escape(query)
        val wrapped = if (wholeWord) "(?<![\\p{L}\\p{N}_])(?:$body)(?![\\p{L}\\p{N}_])" else body
        return try {
            error = null
            Regex(wrapped, options)
        } catch (e: Exception) {
            error = e.message?.lineSequence()?.firstOrNull() ?: "ошибка в выражении"
            null
        }
    }

    private fun compute(buffer: CodeBuffer): List<CodeRange> {
        val pattern = pattern() ?: return emptyList()
        val out = ArrayList<CodeRange>()
        for (line in 0 until buffer.lineCount) {
            for (match in pattern.findAll(buffer.line(line))) {
                if (match.range.isEmpty()) continue
                out += CodeRange(line, match.range.first, match.range.last + 1)
                if (out.size >= LIMIT) return out
            }
        }
        return out
    }

    fun replacementFor(matched: String): String {
        if (!regex) return replacement
        val pattern = pattern() ?: return replacement
        return try {
            pattern.replaceFirst(matched, replacement)
        } catch (e: Exception) {
            replacement
        }
    }

    companion object {
        const val LIMIT = 5000
    }
}
