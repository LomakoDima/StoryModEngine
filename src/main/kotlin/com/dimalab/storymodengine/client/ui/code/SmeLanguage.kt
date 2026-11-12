package com.dimalab.storymodengine.client.ui.code

import com.dimalab.storymodengine.common.scripting.SmeSymbols

enum class SmeSlot {
    NONE, DECLARATION_NAME, DIALOGUE, QUEST, NODE, CUTSCENE, SEQUENCE, EVENT, ZONE, NPC_NAME,
    VARIABLE, EXPRESSION, BEHAVIOR, ITEM, ENTITY, OBJECTIVE, WHEN, WHEN_PLAYER, START, PLAY, STATEMENT, GENERAL,
}

class SmeContext(
    val line: Int,
    val from: Int,
    val prefix: String,
    val inString: Boolean,
    val previous: String?,
    val beforePrevious: String?,
    val lineStart: Boolean,
    val operatorBefore: Boolean,
    val block: String?,
    val slot: SmeSlot,
    val owner: String? = null,
)

class SmeCompletionSource(
    val symbols: List<SmeSymbols.Symbol>,
    val items: () -> List<String> = { emptyList() },
    val entities: () -> List<String> = { emptyList() },
)

object SmeLanguage {

    private val WORD = Regex("[\\p{L}\\p{N}_.:/]+")

    private val DECLARING = setOf("story", "trigger", "sequence", "node", "var", "npc", "shop", "container", "trade")
    private val STATEMENT_BLOCKS = setOf(
        "run", "if", "else", "elseif", "sequence", "onInteract", "onShiftInteract", "option", "raycast", "action",
        "onUse", "onHit", "onMine", "onEat", "onTick", "on", "while", "repeat",
    )
    private val OWNERS = setOf("npc", "item", "trigger", "sequence", "dialogue")
    private val ITEM_EVENTS = listOf(
        "use" to "ПКМ предметом", "hit" to "удар по существу", "mine" to "сломан блок",
        "eat" to "съеден", "tick" to "пока в руке или надет",
    )
    private val NPC_EVENTS = listOf(
        "interact" to "ПКМ по NPC", "shift_interact" to "Shift + ПКМ по NPC", "hit" to "игрок ударил NPC",
        "death" to "NPC погиб", "near 6" to "игрок подошёл на 6 блоков",
    )
    private val ITEM_WORDS = setOf("collect", "item", "gives", "currency")

    val BEHAVIORS = listOf("passive", "hostile", "stationary")
    val OBJECTIVES = listOf("kill", "collect", "talk_to", "interact", "dialogue", "quest", "find_entity")

    fun context(buffer: CodeBuffer, pos: CodePos): SmeContext? {
        val text = buffer.line(pos.line)
        val col = pos.col.coerceIn(0, text.length)
        var inString = false
        var stringStart = -1
        var i = 0
        while (i < col) {
            val c = text[i]
            if (inString) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == '"') inString = false
            } else {
                if (c == '/' && text.getOrNull(i + 1) == '/') return null
                if (c == '"') {
                    inString = true
                    stringStart = i
                }
            }
            i++
        }
        if (!inString && inBlockComment(buffer, pos.line, col)) return null
        val from: Int
        if (inString) {
            from = stringStart + 1
        } else {
            var start = col
            while (start > 0 && CodeEditorState.isWordChar(text[start - 1])) start--
            from = start
        }
        val head = CodeBuffer.stripCode(text.substring(0, if (inString) stringStart else from))
        val words = WORD.findAll(head).toList()
        val previous = words.lastOrNull()?.value
        val beforePrevious = words.getOrNull(words.size - 2)?.value
        val tail = if (words.isEmpty()) head else head.substring(words.last().range.last + 1)
        val operatorBefore = tail.isNotBlank() && tail.trim().last() in "(=!<>&|+-"
        val lineStart = !inString && head.isBlank()
        val blocks = enclosingBlocks(buffer, pos.line, from)
        val block = blocks.firstOrNull()
        val owner = blocks.firstOrNull { it in OWNERS }
        val partial = SmeContext(pos.line, from, text.substring(from, col), inString, previous, beforePrevious, lineStart, operatorBefore, block, SmeSlot.NONE)
        return SmeContext(partial.line, partial.from, partial.prefix, inString, previous, beforePrevious, lineStart, operatorBefore, block, slot(partial), owner)
    }

    private fun inBlockComment(buffer: CodeBuffer, line: Int, col: Int): Boolean {
        var state = SmeHighlighter.NORMAL
        val start = maxOf(0, line - 400)
        for (index in start until line) state = SmeHighlighter.highlight(buffer.line(index), state).endState
        val spans = SmeHighlighter.highlight(buffer.line(line).substring(0, col), state)
        return spans.endState == SmeHighlighter.BLOCK_COMMENT
    }

    fun slot(ctx: SmeContext): SmeSlot {
        val previous = ctx.previous
        val before = ctx.beforePrevious
        if (ctx.inString) {
            return when {
                previous == "enters" -> SmeSlot.ZONE
                previous == "talk_to" || previous == "interact" -> SmeSlot.NPC_NAME
                previous != null && before == null && previous !in SmeHighlighter.KEYWORDS && previous.contains("npc") -> SmeSlot.NPC_NAME
                else -> SmeSlot.NONE
            }
        }
        if (ctx.prefix.firstOrNull()?.isDigit() == true) return SmeSlot.NONE
        if (ctx.lineStart) return SmeSlot.STATEMENT
        if (ctx.operatorBefore) return SmeSlot.EXPRESSION
        return when (previous) {
            "dialogue" -> if (before == null) SmeSlot.DECLARATION_NAME else SmeSlot.DIALOGUE
            "quest" -> if (before == null) SmeSlot.DECLARATION_NAME else SmeSlot.QUEST
            "unlock_quest", "prerequisite" -> SmeSlot.QUEST
            "jump" -> SmeSlot.NODE
            "cinematic" -> SmeSlot.CUTSCENE
            "call" -> SmeSlot.SEQUENCE
            "event" -> SmeSlot.EVENT
            "behavior" -> SmeSlot.BEHAVIOR
            "kill" -> SmeSlot.ENTITY
            "set" -> SmeSlot.VARIABLE
            "when" -> SmeSlot.WHEN
            "player" -> if (before == "when") SmeSlot.WHEN_PLAYER else SmeSlot.GENERAL
            "start" -> SmeSlot.START
            "play" -> SmeSlot.PLAY
            "objective" -> SmeSlot.OBJECTIVE
            "if", "elseif", "gate" -> SmeSlot.EXPRESSION
            in ITEM_WORDS -> SmeSlot.ITEM
            in DECLARING -> if (before == null) SmeSlot.DECLARATION_NAME else SmeSlot.GENERAL
            else -> SmeSlot.GENERAL
        }
    }

    fun enclosingBlock(buffer: CodeBuffer, line: Int, col: Int): String? = enclosingBlocks(buffer, line, col).firstOrNull()

    fun enclosingBlocks(buffer: CodeBuffer, line: Int, col: Int): List<String> {
        val out = ArrayList<String>()
        var depth = 0
        for (index in line downTo maxOf(0, line - 2000)) {
            val raw = buffer.line(index)
            val text = CodeBuffer.stripCode(if (index == line) raw.substring(0, col.coerceAtMost(raw.length)) else raw)
            for (i in text.indices.reversed()) {
                when (text[i]) {
                    '}' -> depth++
                    '{' -> if (depth == 0) out += header(raw, i) else depth--
                }
            }
            if ("story" in out) break
        }
        return out
    }

    fun contextType(head: String, owner: String?): String? = when (head) {
        "self" -> if (owner == "npc") com.dimalab.storymodengine.common.scripting.api.SmeApi.NPC else null
        "player" -> com.dimalab.storymodengine.common.scripting.api.SmeApi.PLAYER
        "target", "attacker" -> com.dimalab.storymodengine.common.scripting.api.SmeApi.ENTITY
        "item" -> if (owner == "item") com.dimalab.storymodengine.common.scripting.api.SmeApi.ITEM else null
        "world" -> com.dimalab.storymodengine.common.scripting.api.SmeApi.WORLD
        else -> null
    }

    fun memberDetail(member: com.dimalab.storymodengine.common.scripting.api.SmeApi.Member): String {
        val parts = ArrayList<String>()
        parts += member.signature()
        if (member.awaitable()) parts += "можно await"
        if (member.doc().isNotEmpty()) parts += member.doc()
        return parts.joinToString(" · ")
    }

    private fun members(ctx: SmeContext, source: SmeCompletionSource): List<CompletionItem>? {
        if (ctx.inString || '.' !in ctx.prefix) return null
        val head = ctx.prefix.substringBefore('.')
        val type = contextType(head, ctx.owner) ?: return null
        val out = ArrayList<CompletionItem>()
        for (member in com.dimalab.storymodengine.common.scripting.api.SmeApi.members(type)) {
            val label = "$head.${member.name()}"
            val insert = when {
                member.property() -> label
                member.paramTypes().isEmpty() -> "$label()"
                else -> "$label($0)"
            }
            out += CompletionItem(label, if (member.property()) CompletionKind.VARIABLE else CompletionKind.COMMAND, memberDetail(member), insert)
        }
        source.symbols.filter { it.kind() == SmeSymbols.VAR && it.name().startsWith("$head.") }.distinctBy { it.name() }.forEach {
            out += CompletionItem(it.name(), CompletionKind.VARIABLE, "переменная истории")
        }
        return out
    }

    private fun header(raw: String, braceAt: Int): String {
        val before = raw.substring(0, braceAt)
        val trimmed = before.trim()
        if (trimmed.startsWith("\"")) return "option"
        if (trimmed.isEmpty()) return "action"
        val words = WORD.findAll(CodeBuffer.stripCode(before)).map { it.value }.filter { it != "}" }.toList()
        return when {
            words.isEmpty() -> "action"
            words.first() == "}" -> words.getOrElse(1) { "action" }
            else -> words.first()
        }
    }

    fun wordAt(buffer: CodeBuffer, pos: CodePos): IntRange? {
        val text = buffer.line(pos.line)
        if (pos.col !in text.indices) return null
        val inString = stringRange(text, pos.col)
        if (inString != null) return inString
        if (!CodeEditorState.isWordChar(text[pos.col])) return null
        var start = pos.col
        var end = pos.col
        while (start > 0 && CodeEditorState.isWordChar(text[start - 1])) start--
        while (end + 1 < text.length && CodeEditorState.isWordChar(text[end + 1])) end++
        while (end > start && (text[end] == '.' || text[end] == ':' || text[end] == '/')) end--
        return start..end
    }

    private fun stringRange(text: String, col: Int): IntRange? {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '/' && text.getOrNull(i + 1) == '/') return null
            if (c == '"') {
                val start = i
                i++
                while (i < text.length && text[i] != '"') {
                    if (text[i] == '\\') i++
                    i++
                }
                if (col in start..minOf(i, text.length - 1)) return if (i - 1 >= start + 1) (start + 1)..(i - 1) else null
            }
            i++
        }
        return null
    }

    fun complete(buffer: CodeBuffer, explicit: Boolean, typed: Char?, source: SmeCompletionSource): CompletionRequest? {
        val ctx = context(buffer, buffer.caret) ?: return null
        if (!explicit && !autoOpen(ctx, typed)) return null
        val items = candidates(ctx, source)
        if (items.isEmpty()) return null
        return CompletionRequest(ctx.line, ctx.from, items)
    }

    private fun autoOpen(ctx: SmeContext, typed: Char?): Boolean {
        if (ctx.slot == SmeSlot.NONE || ctx.slot == SmeSlot.DECLARATION_NAME) return false
        return when {
            typed == null -> false
            typed == ' ' -> ctx.prefix.isEmpty() && ctx.slot !in setOf(SmeSlot.GENERAL, SmeSlot.STATEMENT, SmeSlot.EXPRESSION)
            typed == '"' -> ctx.inString && ctx.prefix.isEmpty()
            typed == '.' -> ctx.prefix.substringBefore('.') in SmeHighlighter.CONTEXT
            typed.isLetter() || typed == '_' -> ctx.prefix.isNotEmpty() && (ctx.slot != SmeSlot.GENERAL || ctx.prefix.length >= 2)
            else -> false
        }
    }

    fun candidates(ctx: SmeContext, source: SmeCompletionSource): List<CompletionItem> {
        val symbols = source.symbols
        fun named(kind: String, completion: CompletionKind): List<CompletionItem> =
            symbols.filter { it.kind() == kind }.distinctBy { it.name() }.map { CompletionItem(it.name(), completion, detailOf(it)) }
        val out = ArrayList<CompletionItem>()
        members(ctx, source)?.let { return it }
        when (ctx.slot) {
            SmeSlot.DIALOGUE -> out += named(SmeSymbols.DIALOGUE, CompletionKind.DIALOGUE)
            SmeSlot.QUEST -> out += named(SmeSymbols.QUEST, CompletionKind.QUEST)
            SmeSlot.NODE -> out += named(SmeSymbols.NODE, CompletionKind.NODE)
            SmeSlot.CUTSCENE -> out += named(SmeSymbols.CUTSCENE, CompletionKind.CUTSCENE)
            SmeSlot.SEQUENCE -> out += named(SmeSymbols.SEQUENCE, CompletionKind.SEQUENCE)
            SmeSlot.EVENT -> out += named(SmeSymbols.EVENT, CompletionKind.EVENT)
            SmeSlot.ZONE -> out += named(SmeSymbols.ZONE, CompletionKind.ZONE)
            SmeSlot.NPC_NAME -> out += named(SmeSymbols.NPC, CompletionKind.NPC)
            SmeSlot.VARIABLE -> out += named(SmeSymbols.VAR, CompletionKind.VARIABLE)
            SmeSlot.EXPRESSION -> {
                out += named(SmeSymbols.VAR, CompletionKind.VARIABLE)
                out += CompletionItem("true", CompletionKind.VALUE)
                out += CompletionItem("false", CompletionKind.VALUE)
                out += objects(ctx.owner)
                out += functions()
            }
            SmeSlot.BEHAVIOR -> BEHAVIORS.forEach { out += CompletionItem(it, CompletionKind.VALUE) }
            SmeSlot.OBJECTIVE -> OBJECTIVES.forEach { out += CompletionItem(it, CompletionKind.KEYWORD, retrigger = it in setOf("dialogue", "quest", "kill", "collect")) }
            SmeSlot.ITEM -> source.items().forEach { out += CompletionItem(it, CompletionKind.ITEM) }
            SmeSlot.ENTITY -> source.entities().forEach { out += CompletionItem(it, CompletionKind.ENTITY) }
            SmeSlot.WHEN -> {
                out += CompletionItem("player enters", CompletionKind.KEYWORD, "игрок входит в зону", "player enters \"$0\"", retrigger = true)
                out += CompletionItem("time", CompletionKind.KEYWORD, "время суток в тиках", "time $0")
                out += CompletionItem("event", CompletionKind.KEYWORD, "событие движка", "event ", retrigger = true)
            }
            SmeSlot.WHEN_PLAYER -> out += CompletionItem("enters", CompletionKind.KEYWORD, "вход в зону", "enters \"$0\"", retrigger = true)
            SmeSlot.START -> {
                out += CompletionItem("dialogue", CompletionKind.KEYWORD, "начать диалог", "dialogue ", retrigger = true)
                out += CompletionItem("quest", CompletionKind.KEYWORD, "выдать квест", "quest ", retrigger = true)
            }
            SmeSlot.PLAY -> out += CompletionItem("cinematic", CompletionKind.KEYWORD, "запустить катсцену", "cinematic ", retrigger = true)
            SmeSlot.STATEMENT -> out += statements(ctx.block, symbols, ctx.owner)
            SmeSlot.GENERAL -> {
                out += named(SmeSymbols.VAR, CompletionKind.VARIABLE)
                SmeHighlighter.KEYWORDS.sorted().forEach { out += CompletionItem(it, CompletionKind.KEYWORD) }
                SmeHighlighter.CONTROL.sorted().forEach { out += CompletionItem(it, CompletionKind.KEYWORD) }
            }
            SmeSlot.NONE, SmeSlot.DECLARATION_NAME -> Unit
        }
        return out
    }

    private fun detailOf(symbol: SmeSymbols.Symbol): String = when {
        symbol.kind() == SmeSymbols.NODE -> "узел в ${symbol.detail()}"
        symbol.kind() == SmeSymbols.VAR -> "= ${symbol.detail()}"
        symbol.local() -> "строка ${symbol.line()}"
        symbol.file().isNotEmpty() -> symbol.file().substringAfterLast('/')
        else -> symbol.detail()
    }

    private fun keyword(label: String, detail: String = "", insert: String = "$label ", retrigger: Boolean = false) =
        CompletionItem(label, CompletionKind.KEYWORD, detail, insert, retrigger)

    private fun snippet(label: String, detail: String, insert: String) = CompletionItem(label, CompletionKind.SNIPPET, detail, insert)

    private fun objects(owner: String?): List<CompletionItem> {
        val out = ArrayList<CompletionItem>()
        fun add(name: String, detail: String) {
            out += CompletionItem(name, CompletionKind.KEYWORD, detail, "$name.", retrigger = true)
        }
        add("player", "игрок, для которого идёт сценарий")
        if (owner == "npc") {
            add("self", "этот NPC")
            add("attacker", "кто ударил или убил NPC (on hit / on death)")
        }
        if (owner == "item") {
            add("item", "предмет в руке")
            add("target", "по кому попали (on hit)")
        }
        add("world", "мир: время, день, дождь")
        return out
    }

    private fun functions(): List<CompletionItem> =
        com.dimalab.storymodengine.common.scripting.api.SmeApi.globals().map {
            CompletionItem(it.name(), CompletionKind.COMMAND, memberDetail(it), if (it.paramTypes().isEmpty()) "${it.name()}()" else "${it.name()}($0)")
        }

    private fun statements(block: String?, symbols: List<SmeSymbols.Symbol>, owner: String? = null): List<CompletionItem> {
        val out = ArrayList<CompletionItem>()
        fun commands() {
            symbols.filter { it.kind() == SmeSymbols.COMMAND }.sortedBy { it.name() }.forEach {
                out += CompletionItem(it.name(), CompletionKind.COMMAND, it.detail(), if (it.detail().isEmpty()) it.name() else it.name() + " ")
            }
        }
        when (block) {
            null -> out += snippet("story", "новая история", "story $0 {\n}")
            "story" -> {
                out += snippet("on player enters", "игрок вошёл в зону", "on player enters \"$0\" once {\n}")
                out += snippet("on time", "время суток в тиках", "on time $0 {\n}")
                out += snippet("on event", "событие движка", "on quest.completed {\n\t$0\n}")
                out += snippet("trigger", "именованный триггер", "trigger $0 {\n\twhen \n\tonce\n\trun {\n\t}\n}")
                out += snippet("dialogue", "диалог", "dialogue $0 {\n\tNarrator: \"\"\n\tend\n}")
                out += snippet("quest", "квест", "quest $0 {\n\ttitle \"\"\n\tdescription \"\"\n\tobjective kill zombie 1\n\treward {\n\t\txp 10\n\t}\n}")
                out += snippet("sequence", "последовательность", "sequence $0 {\n}")
                out += snippet("item", "логика предмета", "item $0 {\n\tcooldown 1s\n\ton use {\n\t}\n}")
                out += snippet("npc", "логика NPC (сам NPC — в редакторе NPC)", "npc \"$0\" {\n\ton interact {\n\t}\n}")
                out += keyword("var", "переменная", "var $0 = 0")
                out += keyword("include", "подключить файл", "include \"$0\"")
                listOf("shop", "container", "trade").forEach { out += keyword(it, "", "$it \"$0\" {\n}") }
            }
            "item" -> {
                out += keyword("cooldown", "перезарядка ПКМ в тиках", "cooldown $0")
                out += keyword("tick", "интервал onTick в тиках", "tick $0")
                for ((event, detail) in ITEM_EVENTS) out += snippet("on $event", detail, "on $event {\n\t$0\n}")
            }
            "trigger" -> {
                out += keyword("when", "условие", retrigger = true)
                listOf("once", "repeat", "persistent", "shared", "per_player").forEach { out += keyword(it, insert = it) }
                out += snippet("run", "действия", "run {\n\t$0\n}")
            }
            "dialogue" -> {
                symbols.filter { it.kind() == SmeSymbols.SPEAKER }.distinctBy { it.name() }.forEach {
                    out += CompletionItem(it.name(), CompletionKind.SPEAKER, "реплика", "${it.name()}: \"$0\"")
                }
                out += snippet("choice", "выбор", "choice {\n\t\"$0\" {\n\t}\n}")
                out += keyword("node", "узел")
                out += keyword("jump", "перейти к узлу", retrigger = true)
                out += keyword("gate", "условие продолжения", "gate ($0)")
                out += keyword("end", "конец диалога", "end")
                out += snippet("{ }", "блок действий", "{\n\t$0\n}")
            }
            "choice" -> out += snippet("\"…\"", "вариант ответа", "\"$0\" {\n}")
            "quest" -> {
                out += keyword("title", "", "title \"$0\"")
                out += keyword("description", "", "description \"$0\"")
                out += keyword("objective", "цель", retrigger = true)
                out += snippet("reward", "награда", "reward {\n\t$0\n}")
                out += keyword("prerequisite", "требуется квест", retrigger = true)
                out += keyword("category", "", "category \"$0\"")
            }
            "reward" -> {
                out += keyword("item", "предмет", retrigger = true)
                out += keyword("xp", "опыт", "xp $0")
                out += keyword("command", "команда", "command \"$0\"")
                out += keyword("unlock_quest", "открыть квест", retrigger = true)
            }
            "npc" -> {
                for ((event, detail) in NPC_EVENTS) out += snippet("on $event", detail, "on $event {\n\t$0\n}")
            }
            in STATEMENT_BLOCKS -> {
                out += objects(owner)
                out += keyword("let", "локальное значение", "let $0 = ")
                out += snippet("if", "условие", "if $0 {\n}")
                out += snippet("while", "повторять, пока условие верно", "while $0 {\n}")
                out += snippet("repeat", "повторить N раз", "repeat $0 {\n}")
                out += keyword("wait", "пауза: 20 тиков = 1s", "wait $0")
                out += keyword("wait until", "ждать, пока условие не станет верным", "wait until $0")
                out += keyword("await", "дождаться конца действия", "await ", retrigger = true)
                out += keyword("start dialogue", "начать диалог", "start dialogue ", retrigger = true)
                out += keyword("start quest", "выдать квест", "start quest ", retrigger = true)
                out += keyword("play cinematic", "катсцена", "play cinematic ", retrigger = true)
                out += keyword("call", "вызвать последовательность", retrigger = true)
                out += keyword("jump", "перейти", retrigger = true)
                out += keyword("return", "", "return")
                out += keyword("end", "", "end")
                out += functions()
                commands()
            }
            else -> {
                (SmeHighlighter.KEYWORDS + SmeHighlighter.CONTROL).sorted().forEach { out += keyword(it) }
                commands()
            }
        }
        return out
    }
}
