package com.dimalab.storymodengine.client.editor.assetedit.editors

import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.ui.code.CodeBuffer
import com.dimalab.storymodengine.client.ui.code.CodeEditorState
import com.dimalab.storymodengine.client.ui.code.CodePos
import com.dimalab.storymodengine.client.ui.code.CompletionProvider
import com.dimalab.storymodengine.client.ui.code.SmeCompletionSource
import com.dimalab.storymodengine.client.ui.code.SmeLanguage
import com.dimalab.storymodengine.client.ui.code.SmeSlot
import com.dimalab.storymodengine.common.scripting.SmeSymbols
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries

object ScriptNavigation {

    private val pending = HashMap<ResourceLocation, Pair<String, String>>()

    fun request(file: ResourceLocation, kind: String, name: String) {
        pending[file] = kind to name
    }

    fun take(file: ResourceLocation): Pair<String, String>? = pending.remove(file)

    fun locate(buffer: CodeBuffer, kind: String, name: String): CodePos? {
        val pattern = Regex("^\\s*${Regex.escape(kind)}\\s+(${Regex.escape(name)})(?![\\p{L}\\p{N}_.])")
        for (line in 0 until buffer.lineCount) {
            val match = pattern.find(buffer.line(line)) ?: continue
            return CodePos(line, match.groups[1]!!.range.first)
        }
        return null
    }
}

sealed class ScriptTarget {
    class Local(val symbol: SmeSymbols.Symbol) : ScriptTarget()
    class Remote(val file: ResourceLocation, val symbol: SmeSymbols.Symbol) : ScriptTarget()
    class Cutscene(val id: ResourceLocation) : ScriptTarget()
    class Usages(val word: String) : ScriptTarget()
    class Info(val title: String, val text: String) : ScriptTarget()
    class ProjectItem(val id: ResourceLocation) : ScriptTarget()
}

class ScriptIntel(private val editor: CodeEditorState, private val symbols: () -> List<SmeSymbols.Symbol>) {

    private val buffer get() = editor.buffer

    fun install() {
        editor.completionProvider = CompletionProvider { buffer, explicit, typed ->
            SmeLanguage.complete(buffer, explicit, typed, SmeCompletionSource(symbols(), ::itemIds, ::entityIds))
        }
        editor.definitionProvider = { pos -> goTo(pos) }
        editor.linkProvider = { pos -> resolve(pos)?.first }
        editor.hoverProvider = { pos -> resolve(pos)?.second?.let(::describe) }
    }

    fun resolve(pos: CodePos): Pair<IntRange, ScriptTarget>? {
        val range = SmeLanguage.wordAt(buffer, pos) ?: return null
        val word = buffer.line(pos.line).substring(range.first, range.last + 1)
        if (word.isEmpty() || word.first().isDigit()) return null
        val context = SmeLanguage.context(buffer, CodePos(pos.line, range.first)) ?: return null
        val all = symbols()
        fun find(kind: String): SmeSymbols.Symbol? =
            all.firstOrNull { it.kind() == kind && it.name() == word && it.local() } ?: all.firstOrNull { it.kind() == kind && it.name() == word }
        if (context.slot == SmeSlot.ITEM) {
            val id = ResourceLocation.tryParse(if (word.contains(':')) word else "minecraft:$word")
            val project = id?.takeIf { com.dimalab.storymodengine.common.item.ItemDefinitions.contains(it) }
                ?: ResourceLocation.tryParse(if (word.contains(':')) word else "storymodengine:$word")?.takeIf { com.dimalab.storymodengine.common.item.ItemDefinitions.contains(it) }
            if (project != null) return range to ScriptTarget.ProjectItem(project)
            return null
        }
        val symbol = when (context.slot) {
            SmeSlot.DECLARATION_NAME -> return range to ScriptTarget.Usages(word)
            SmeSlot.DIALOGUE -> find(SmeSymbols.DIALOGUE)
            SmeSlot.QUEST -> find(SmeSymbols.QUEST)
            SmeSlot.NODE -> find(SmeSymbols.NODE)
            SmeSlot.CUTSCENE -> find(SmeSymbols.CUTSCENE)
            SmeSlot.SEQUENCE -> find(SmeSymbols.SEQUENCE)
            SmeSlot.EVENT -> find(SmeSymbols.EVENT)
            SmeSlot.ZONE -> find(SmeSymbols.ZONE)
            SmeSlot.NPC_NAME -> find(SmeSymbols.NPC)
            SmeSlot.STATEMENT -> find(SmeSymbols.COMMAND) ?: find(SmeSymbols.VAR)
            SmeSlot.NONE -> if (context.inString) null else find(SmeSymbols.VAR)
            else -> find(SmeSymbols.VAR) ?: find(SmeSymbols.COMMAND)
        } ?: return null
        val target = when {
            symbol.kind() == SmeSymbols.COMMAND -> ScriptTarget.Info("Команда ${symbol.name()}", symbol.detail().ifEmpty { "без аргументов" })
            symbol.kind() == SmeSymbols.EVENT -> ScriptTarget.Info("Событие ${symbol.name()}", "Событие движка")
            symbol.kind() == SmeSymbols.ZONE -> ScriptTarget.Info("Зона ${symbol.name()}", "Зона, размещённая в мире")
            symbol.kind() == SmeSymbols.CUTSCENE -> ScriptTarget.Cutscene(ResourceLocation.tryParse(symbol.detail()) ?: return null)
            symbol.local() -> ScriptTarget.Local(symbol)
            symbol.file().isNotEmpty() -> ScriptTarget.Remote(ResourceLocation.tryParse(symbol.file()) ?: return null, symbol)
            else -> ScriptTarget.Info("${kindTitle(symbol.kind())} ${symbol.name()}", "Объявлен в JSON-файле, а не в сценарии")
        }
        return range to target
    }

    fun describe(target: ScriptTarget): String? = when (target) {
        is ScriptTarget.Local -> when (target.symbol.kind()) {
            SmeSymbols.VAR -> "var ${target.symbol.name()} = ${target.symbol.detail()}"
            SmeSymbols.NODE -> "узел ${target.symbol.name()} в диалоге ${target.symbol.detail()} · строка ${target.symbol.line()}"
            else -> "${kindTitle(target.symbol.kind())} ${target.symbol.name()} · строка ${target.symbol.line()}\nCtrl+клик — перейти"
        }
        is ScriptTarget.Remote -> "${kindTitle(target.symbol.kind())} ${target.symbol.name()}\n${target.file.path.substringAfterLast('/')} · Ctrl+клик — открыть"
        is ScriptTarget.Cutscene -> "Катсцена ${target.id}\nCtrl+клик — открыть в редакторе"
        is ScriptTarget.Info -> "${target.title}\n${target.text}"
        is ScriptTarget.Usages -> null
        is ScriptTarget.ProjectItem -> com.dimalab.storymodengine.common.item.ItemDefinitions.get(target.id)?.let { "Предмет «${it.name()}»\nCtrl+клик — открыть редактор предмета" }
    }

    fun goTo(pos: CodePos): Boolean {
        val (_, target) = resolve(pos) ?: run {
            val range = SmeLanguage.wordAt(buffer, pos) ?: return false
            EditorNotifications.info("Объявление не найдено", buffer.line(pos.line).substring(range.first, range.last + 1))
            return true
        }
        when (target) {
            is ScriptTarget.Local -> {
                val line = (target.symbol.line() - 1).coerceIn(0, buffer.lineCount - 1)
                val text = buffer.line(line)
                val col = text.indexOf(target.symbol.name(), (target.symbol.column() - 1).coerceIn(0, text.length)).takeIf { it >= 0 } ?: (target.symbol.column() - 1)
                editor.jumpTo(line, col)
            }
            is ScriptTarget.Remote -> openScript(target.file, target.symbol.kind(), target.symbol.name())
            is ScriptTarget.Cutscene -> openCutscene(target.id)
            is ScriptTarget.Usages -> {
                val search = editor.search
                search.query = target.word
                search.wholeWord = true
                search.regex = false
                search.caseSensitive = true
                search.open = true
                editor.findNext()
            }
            is ScriptTarget.Info -> EditorNotifications.info(target.title, target.text)
            is ScriptTarget.ProjectItem -> {
                val file = com.dimalab.storymodengine.common.item.ItemDefinitions.fileId(target.id)
                val name = com.dimalab.storymodengine.common.item.ItemDefinitions.get(target.id)?.name() ?: target.id.path
                EditorDocuments.openEditor(AssetIndex.itemEntry(file, name, null))
            }
        }
        return true
    }

    private fun openScript(file: ResourceLocation, kind: String, name: String) {
        ScriptNavigation.request(file, kind, name)
        val entry = AssetIndex.snapshot?.all?.firstOrNull { it.kind == AssetKind.SCRIPT && it.id == file }
            ?: AssetIndex.scriptEntry(file, null, AssetSource.MODS, "?")
        EditorDocuments.openEditor(entry)
    }

    private fun openCutscene(id: ResourceLocation) {
        val entry = AssetIndex.snapshot?.all?.firstOrNull {
            it.kind == AssetKind.CUTSCENE && com.dimalab.storymodengine.client.editor.cutscene.CutsceneCatalog.cutsceneId(it.id) == id
        }
        if (entry == null) {
            EditorNotifications.info("Катсцена $id", "Файл катсцены не найден в браузере контента")
            return
        }
        EditorDocuments.openEditor(entry)
    }

    private fun kindTitle(kind: String): String = when (kind) {
        SmeSymbols.DIALOGUE -> "Диалог"
        SmeSymbols.QUEST -> "Квест"
        SmeSymbols.TRIGGER -> "Триггер"
        SmeSymbols.SEQUENCE -> "Последовательность"
        SmeSymbols.NODE -> "Узел"
        SmeSymbols.NPC -> "NPC"
        SmeSymbols.STORY -> "История"
        else -> kind
    }

    companion object {
        private var items: List<String>? = null
        private var entities: List<String>? = null

        fun itemIds(): List<String> {
            val registered = items ?: ForgeRegistries.ITEMS.keys.map(::shortId).sorted().also { items = it }
            val project = com.dimalab.storymodengine.common.item.ItemDefinitions.all().map { it.id().toString() }.filter { it !in registered }
            return if (project.isEmpty()) registered else project.sorted() + registered
        }

        fun entityIds(): List<String> = entities ?: ForgeRegistries.ENTITY_TYPES.keys.map(::shortId).sorted().also { entities = it }

        private fun shortId(id: ResourceLocation): String = if (id.namespace == "minecraft") id.path else id.toString()
    }
}
