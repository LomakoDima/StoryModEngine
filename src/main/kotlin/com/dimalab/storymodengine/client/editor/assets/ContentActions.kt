package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.history.EditorCommand
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.dimalab.storymodengine.common.item.ItemDefinitions
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.Util
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ContentActions {

    private val NAME = Regex("^[a-z0-9_.-]+$")
    private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")

    var renaming by mutableStateOf<AssetEntry?>(null)
        private set
    var renameText by mutableStateOf("")
    var deleting by mutableStateOf<List<AssetEntry>>(emptyList())
        private set

    private class Rewrite(val path: Path, val before: String, val after: String)

    private class FileSet(val entry: AssetEntry, val files: List<Path>, val stem: String, val id: ResourceLocation?, val logicId: ResourceLocation?)

    fun editable(entry: AssetEntry): Boolean =
        entry.packId == ProjectPack.ID && entry.kind != AssetKind.CREATIVE_TABS && entry.kind != AssetKind.NPC_INSTANCE && primary(entry) != null

    fun renamable(entry: AssetEntry): Boolean = editable(entry) && !entry.sequence

    fun movable(entry: AssetEntry): Boolean = renamable(entry) && primary(entry)?.startsWith(assetsRoot()) == true

    private fun packRoot(): Path = ProjectPack.directory()

    private fun assetsRoot(): Path = packRoot().resolve("assets")

    private fun dataRoot(): Path = packRoot().resolve("data")

    private fun trashRoot(): Path = FMLPaths.GAMEDIR.get().resolve("sme_trash")

    private fun primary(entry: AssetEntry): Path? {
        val data = dataRoot().resolve(entry.id.namespace).resolve(entry.id.path)
        if (Files.isRegularFile(data)) return data
        val asset = assetsRoot().resolve(entry.id.namespace).resolve(entry.id.path)
        return asset.takeIf { Files.isRegularFile(it) }
    }

    private fun stemOf(path: Path): String = path.fileName.toString().substringBefore('.')

    private fun fileSet(entry: AssetEntry): FileSet? {
        val main = primary(entry) ?: return null
        val files = LinkedHashSet<Path>()
        files.add(main)
        if (entry.sequence) {
            for (frame in entry.frames) {
                assetsRoot().resolve(frame.namespace).resolve(frame.path).takeIf { Files.isRegularFile(it) }?.let { files.add(it) }
            }
        }
        for (file in files.toList()) {
            for (suffix in listOf(".mcmeta", ".smemeta")) {
                file.resolveSibling(file.fileName.toString() + suffix).takeIf { Files.isRegularFile(it) }?.let { files.add(it) }
            }
        }
        var id: ResourceLocation? = null
        var logic: ResourceLocation? = null
        when (entry.kind) {
            AssetKind.CUSTOM_ITEM -> {
                id = ItemDefinitions.itemIdOfFile(entry.id)
                logic = id?.let { ResourceLocation(it.namespace, "storymodengine/stories/items/${it.path}.sme") }
            }
            AssetKind.NPC_TEMPLATE -> {
                id = NpcTemplates.idOfFile(entry.id)
                logic = id?.let { NpcTemplates.logicFileId(it) }
            }
            else -> Unit
        }
        logic?.let { dataRoot().resolve(it.namespace).resolve(it.path) }?.takeIf { Files.isRegularFile(it) }?.let { files.add(it) }
        return FileSet(entry, files.toList(), stemOf(main), id, logic)
    }

    fun requestRename(entry: AssetEntry) {
        if (!renamable(entry)) return
        renaming = entry
        renameText = primary(entry)?.let { stemOf(it) } ?: entry.name
    }

    fun dismissRename() {
        renaming = null
    }

    fun applyRename() {
        val entry = renaming ?: return
        val target = renameText.trim().lowercase(Locale.ROOT)
        if (!NAME.matches(target)) {
            EditorNotifications.error("Не переименовано", "Имя может содержать только a-z, 0-9, _ - .")
            return
        }
        renaming = null
        val set = fileSet(entry) ?: return
        if (target == set.stem) return
        val moves = set.files.map { it to renamed(it, set.stem, target) }
        if (moves.any { (_, to) -> Files.exists(to) }) {
            EditorNotifications.error("Не переименовано", "Файл с именем «$target» уже есть")
            return
        }
        val rewrites = idRewrites(set, target, moves.map { it.second })
        closeDocuments(listOf(entry))
        val command = MovesCommand("Переименовать: ${set.stem} → $target", moves, rewrites)
        if (!command.apply()) return
        EditorHistory.push(command)
        if (entry.kind == AssetKind.CUSTOM_ITEM) {
            EditorNotifications.warning("Нужен перезапуск", "Новый id предмета появится в игре после перезапуска")
        }
        refresh()
    }

    fun requestDelete(entries: List<AssetEntry>) {
        val targets = entries.filter { editable(it) }
        if (targets.isNotEmpty()) deleting = targets
    }

    fun dismissDelete() {
        deleting = emptyList()
    }

    fun deletingFiles(): List<String> = deleting.flatMap { entry -> fileSet(entry)?.files.orEmpty() }
        .map { packRoot().relativize(it).toString().replace('\\', '/') }

    fun applyDelete() {
        val targets = deleting
        deleting = emptyList()
        if (targets.isEmpty()) return
        val sets = targets.mapNotNull { fileSet(it) }
        val stamp = trashRoot().resolve(LocalDateTime.now().format(STAMP))
        val moves = sets.flatMap { set -> set.files.map { it to stamp.resolve(packRoot().relativize(it).toString()) } }
        closeDocuments(targets)
        val title = if (sets.size == 1) "Удалить: ${sets[0].stem}" else "Удалить: ${sets.size} ассетов"
        val command = MovesCommand(title, moves, emptyList())
        if (!command.apply()) return
        EditorHistory.push(command)
        EditorNotifications.success("Удалено в корзину", "Ctrl+Z — вернуть; файлы лежат в sme_trash")
        refresh()
    }

    fun duplicate(entries: List<AssetEntry>) {
        val sets = entries.filter { renamable(it) }.mapNotNull { fileSet(it) }
        if (sets.isEmpty()) return
        val copies = ArrayList<Pair<Path, Path>>()
        val rewrites = ArrayList<Rewrite>()
        for (set in sets) {
            val target = freeStem(set)
            val pairs = set.files.map { it to renamed(it, set.stem, target) }
            copies += pairs
            rewrites += idRewrites(set, target, pairs.map { it.second }, fromCopies = pairs)
        }
        val title = if (sets.size == 1) "Дублировать: ${sets[0].stem}" else "Дублировать: ${sets.size} ассетов"
        val command = CopiesCommand(title, copies, rewrites)
        if (!command.apply()) return
        EditorHistory.push(command)
        if (sets.any { it.entry.kind == AssetKind.CUSTOM_ITEM }) {
            EditorNotifications.warning("Нужен перезапуск", "Копия предмета получит свой id после перезапуска игры")
        }
        refresh()
    }

    fun canMove(entries: List<AssetEntry>, folderKey: String): Boolean {
        val target = folderPath(folderKey) ?: return false
        return entries.isNotEmpty() && entries.all { movable(it) && primary(it)?.parent != target }
    }

    fun move(entries: List<AssetEntry>, folderKey: String) {
        if (!canMove(entries, folderKey)) return
        val target = folderPath(folderKey) ?: return
        val moves = entries.mapNotNull { fileSet(it) }.flatMap { set -> set.files.map { it to target.resolve(it.fileName.toString()) } }
        if (moves.any { (_, to) -> Files.exists(to) }) {
            EditorNotifications.error("Не перемещено", "В папке уже есть файл с таким именем")
            return
        }
        closeDocuments(entries)
        val command = MovesCommand("Переместить: ${entries.size}", moves, emptyList())
        if (!command.apply()) return
        EditorHistory.push(command)
        refresh()
    }

    fun reveal(entry: AssetEntry) {
        val file = primary(entry) ?: return
        reveal(file)
    }

    fun openTrash() {
        val root = trashRoot()
        Files.createDirectories(root)
        Util.getPlatform().openFile(root.toFile())
    }

    fun restoreLast() {
        val root = trashRoot()
        if (!Files.isDirectory(root)) {
            EditorNotifications.warning("Корзина пуста", "Нечего восстанавливать")
            return
        }
        val latest = Files.list(root).use { stream -> stream.filter { Files.isDirectory(it) }.toList() }.maxByOrNull { it.fileName.toString() }
        if (latest == null) {
            EditorNotifications.warning("Корзина пуста", "Нечего восстанавливать")
            return
        }
        val files = Files.walk(latest).use { stream -> stream.filter { Files.isRegularFile(it) }.toList() }
        val moves = files.map { it to packRoot().resolve(latest.relativize(it).toString()) }
        if (moves.any { (_, to) -> Files.exists(to) }) {
            EditorNotifications.error("Не восстановлено", "В проекте уже есть файлы с теми же именами")
            return
        }
        val command = MovesCommand("Восстановить из корзины: ${files.size}", moves, emptyList())
        if (!command.apply()) return
        EditorHistory.push(command)
        try {
            Files.walk(latest).use { stream -> stream.sorted(Comparator.reverseOrder()).forEach { if (Files.isDirectory(it)) Files.deleteIfExists(it) } }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Trash folder {} not removed: {}", latest, e.toString())
        }
        EditorNotifications.success("Восстановлено", "${files.size} файлов вернулось в ${ProjectPack.NAME}")
        refresh()
    }

    private fun reveal(file: Path) {
        try {
            if (Util.getPlatform() == Util.OS.WINDOWS) {
                ProcessBuilder("explorer.exe", "/select,", file.toAbsolutePath().toString()).start()
            } else {
                Util.getPlatform().openFile(file.parent.toFile())
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not open the file explorer: {}", e.toString())
        }
    }

    private fun folderPath(folderKey: String): Path? {
        if (!folderKey.startsWith("ns:")) return null
        val parts = folderKey.removePrefix("ns:").split('/')
        val namespace = parts.firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        var path = assetsRoot().resolve(namespace)
        for (segment in parts.drop(1)) path = path.resolve(segment)
        return path
    }

    private fun renamed(file: Path, oldStem: String, newStem: String): Path {
        val name = file.fileName.toString()
        val rest = if (name.startsWith(oldStem)) name.substring(oldStem.length) else name.substring(name.indexOf('.').coerceAtLeast(0))
        return file.resolveSibling(newStem + rest)
    }

    private fun freeStem(set: FileSet): String {
        var index = 1
        while (true) {
            val candidate = if (index == 1) "${set.stem}_copy" else "${set.stem}_copy$index"
            if (set.files.none { Files.exists(renamed(it, set.stem, candidate)) }) return candidate
            index++
        }
    }

    private fun idRewrites(set: FileSet, newStem: String, targets: List<Path>, fromCopies: List<Pair<Path, Path>> = emptyList()): List<Rewrite> {
        val id = set.id ?: return emptyList()
        val logicId = set.logicId ?: return emptyList()
        val logicFile = dataRoot().resolve(logicId.namespace).resolve(logicId.path)
        val index = set.files.indexOf(logicFile)
        if (index < 0) return emptyList()
        val source = if (fromCopies.isNotEmpty()) fromCopies[index].first else logicFile
        val text = try {
            Files.readString(source)
        } catch (e: Exception) {
            return emptyList()
        }
        val path = id.path
        val newPath = if (path.substringAfterLast('/') == set.stem) path.dropLast(set.stem.length) + newStem else path
        val newId = ResourceLocation.tryBuild(id.namespace, newPath) ?: return emptyList()
        val updated = text.replace(id.toString(), newId.toString())
        if (updated == text) return emptyList()
        return listOf(Rewrite(targets[index], text, updated))
    }

    private fun closeDocuments(entries: List<AssetEntry>) {
        for (entry in entries) {
            if (AssetDocuments.get(entry.key) != null) EditorDocuments.discardAndClose(entry.key)
        }
    }

    private fun refresh() {
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
    }

    private fun move(from: Path, to: Path) {
        Files.createDirectories(to.parent)
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun failure(action: String, e: Exception): Boolean {
        EngineLog.channel("Editor").error("Failed: $action", e)
        EditorNotifications.error("Не удалось", "$action: ${e.message ?: e.toString()}")
        return false
    }

    private class MovesCommand(override val title: String, private val moves: List<Pair<Path, Path>>, private val rewrites: List<Rewrite>) : EditorCommand {
        override val icon: String get() = "file"

        fun apply(): Boolean {
            val done = ArrayList<Pair<Path, Path>>()
            return try {
                for ((from, to) in moves) {
                    move(from, to)
                    done += from to to
                }
                for (rewrite in rewrites) Files.writeString(rewrite.path, rewrite.after)
                true
            } catch (e: Exception) {
                for ((from, to) in done.asReversed()) runCatching { move(to, from) }
                failure(title, e)
            }
        }

        override fun redo() {
            if (apply()) refresh()
        }

        override fun undo() {
            try {
                for (rewrite in rewrites) Files.writeString(rewrite.path, rewrite.before)
                for ((from, to) in moves.asReversed()) move(to, from)
            } catch (e: Exception) {
                failure("отменить «$title»", e)
            }
            refresh()
        }
    }

    private class CopiesCommand(override val title: String, private val copies: List<Pair<Path, Path>>, private val rewrites: List<Rewrite>) : EditorCommand {
        override val icon: String get() = "duplicate"

        fun apply(): Boolean {
            val created = ArrayList<Path>()
            return try {
                for ((from, to) in copies) {
                    Files.createDirectories(to.parent)
                    Files.copy(from, to)
                    created.add(to)
                }
                for (rewrite in rewrites) Files.writeString(rewrite.path, rewrite.after)
                true
            } catch (e: Exception) {
                for (path in created) runCatching { Files.deleteIfExists(path) }
                failure(title, e)
            }
        }

        override fun redo() {
            if (apply()) refresh()
        }

        override fun undo() {
            try {
                val stamp = trashRoot().resolve(LocalDateTime.now().format(STAMP))
                for ((_, to) in copies) {
                    if (Files.exists(to)) move(to, stamp.resolve(packRoot().relativize(to).toString()))
                }
            } catch (e: Exception) {
                failure("отменить «$title»", e)
            }
            refresh()
        }
    }
}
