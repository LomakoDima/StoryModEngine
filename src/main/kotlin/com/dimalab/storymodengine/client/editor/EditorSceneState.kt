package com.dimalab.storymodengine.client.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files
import java.util.UUID

object EditorSceneState {

    var revision by mutableStateOf(0)
        private set

    private val hidden = HashSet<UUID>()
    private val locked = HashSet<UUID>()
    private val folders = HashMap<UUID, String>()
    private val emptyFolders = LinkedHashSet<String>()
    private var worldKey: String? = null

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_scene.json")

    fun currentWorldKey(): String? {
        val minecraft = Minecraft.getInstance()
        if (minecraft.level == null) return null
        minecraft.singleplayerServer?.let { return "sp:" + it.worldData.levelName }
        return minecraft.currentServer?.let { "mp:" + it.ip } ?: "unknown"
    }

    private fun ensureLoaded() {
        val key = currentWorldKey() ?: return
        if (key == worldKey) return
        worldKey = key
        hidden.clear()
        locked.clear()
        folders.clear()
        emptyFolders.clear()
        try {
            if (Files.exists(file)) {
                val root = JsonParser.parseString(Files.readString(file)).asJsonObject
                val world = root.getAsJsonObject(key)
                if (world != null) {
                    world.getAsJsonArray("hidden")?.forEach { runCatching { hidden += UUID.fromString(it.asString) } }
                    world.getAsJsonArray("locked")?.forEach { runCatching { locked += UUID.fromString(it.asString) } }
                    world.getAsJsonObject("folders")?.entrySet()?.forEach { (uuid, path) ->
                        runCatching { folders[UUID.fromString(uuid)] = path.asString }
                    }
                    world.getAsJsonArray("emptyFolders")?.forEach { emptyFolders += it.asString }
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось прочитать editor_scene.json: {}", e.toString())
        }
    }

    private fun save() {
        val key = worldKey ?: return
        try {
            val root = if (Files.exists(file)) JsonParser.parseString(Files.readString(file)).asJsonObject else JsonObject()
            val world = JsonObject()
            world.add("hidden", JsonArray().also { array -> hidden.forEach { array.add(it.toString()) } })
            world.add("locked", JsonArray().also { array -> locked.forEach { array.add(it.toString()) } })
            world.add("folders", JsonObject().also { obj -> folders.forEach { (uuid, path) -> obj.addProperty(uuid.toString(), path) } })
            world.add("emptyFolders", JsonArray().also { array -> emptyFolders.forEach { array.add(it) } })
            root.add(key, world)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(root))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось сохранить editor_scene.json: {}", e.toString())
        }
    }

    private fun changed() {
        revision++
        save()
    }

    private var groupDepth = 0
    private var groupBefore: String? = null
    private var groupTitle = ""

    fun snapshot(): String {
        ensureLoaded()
        val world = JsonObject()
        world.add("hidden", JsonArray().also { array -> hidden.forEach { array.add(it.toString()) } })
        world.add("locked", JsonArray().also { array -> locked.forEach { array.add(it.toString()) } })
        world.add("folders", JsonObject().also { obj -> folders.forEach { (uuid, path) -> obj.addProperty(uuid.toString(), path) } })
        world.add("emptyFolders", JsonArray().also { array -> emptyFolders.forEach { array.add(it) } })
        return world.toString()
    }

    fun restore(json: String) {
        ensureLoaded()
        hidden.clear()
        locked.clear()
        folders.clear()
        emptyFolders.clear()
        val world = JsonParser.parseString(json).asJsonObject
        world.getAsJsonArray("hidden")?.forEach { runCatching { hidden += UUID.fromString(it.asString) } }
        world.getAsJsonArray("locked")?.forEach { runCatching { locked += UUID.fromString(it.asString) } }
        world.getAsJsonObject("folders")?.entrySet()?.forEach { (uuid, path) -> runCatching { folders[UUID.fromString(uuid)] = path.asString } }
        world.getAsJsonArray("emptyFolders")?.forEach { emptyFolders += it.asString }
        changed()
    }

    fun <T> record(title: String, block: () -> T): T {
        ensureLoaded()
        if (groupDepth == 0) {
            groupBefore = snapshot()
            groupTitle = title
        }
        groupDepth++
        try {
            return block()
        } finally {
            groupDepth--
            if (groupDepth == 0) {
                val before = groupBefore
                groupBefore = null
                val after = snapshot()
                if (before != null && before != after) {
                    com.dimalab.storymodengine.client.editor.history.EditorHistory.push(SceneStateCommand(groupTitle, before, after))
                }
            }
        }
    }

    fun isHidden(entity: Entity): Boolean {
        ensureLoaded()
        return entity.uuid in hidden
    }

    fun isLocked(entity: Entity): Boolean {
        ensureLoaded()
        return entity.uuid in locked
    }

    fun setHidden(entity: Entity, value: Boolean) = record(if (value) "Скрыть" else "Показать") {
        if (value) hidden += entity.uuid else hidden -= entity.uuid
        changed()
    }

    fun setHiddenAll(entities: Collection<Entity>, value: Boolean, title: String) = record(title) {
        for (entity in entities) if (value) hidden += entity.uuid else hidden -= entity.uuid
        changed()
    }

    fun showAll() = record("Показать всё") {
        hidden.clear()
        changed()
    }

    fun hiddenUuids(): Set<UUID> {
        ensureLoaded()
        return HashSet(hidden)
    }

    fun setHiddenUuids(values: Set<UUID>, title: String) = record(title) {
        hidden.clear()
        hidden.addAll(values)
        changed()
    }

    fun setLocked(entity: Entity, value: Boolean) = record(if (value) "Заблокировать" else "Разблокировать") {
        if (value) locked += entity.uuid else locked -= entity.uuid
        changed()
    }

    fun folderOf(entity: Entity): String? {
        ensureLoaded()
        return folders[entity.uuid]
    }

    fun setFolder(entity: Entity, folder: String?) = record(if (folder.isNullOrBlank()) "Убрать из папки" else "В папку: $folder") {
        if (folder.isNullOrBlank()) folders -= entity.uuid else {
            folders[entity.uuid] = folder
            emptyFolders -= folder
        }
        changed()
    }

    fun folderNames(): List<String> {
        ensureLoaded()
        return (folders.values.toSet() + emptyFolders).sorted()
    }

    fun createFolder(): String = record("Новая папка") {
        val existing = folderNames().toSet()
        var index = 1
        var name = "Папка"
        while (name in existing) {
            index++
            name = "Папка $index"
        }
        emptyFolders += name
        changed()
        name
    }

    fun renameFolder(from: String, to: String) = record("Переименовать папку") {
        val target = to.trim()
        if (target.isEmpty() || target == from) return@record
        for (key in folders.keys.toList()) {
            if (folders[key] == from) folders[key] = target
        }
        if (emptyFolders.remove(from)) emptyFolders += target
        changed()
    }

    fun deleteFolder(name: String) = record("Удалить папку: $name") {
        folders.entries.removeIf { it.value == name }
        emptyFolders -= name
        changed()
    }
}

class SceneStateCommand(override val title: String, private val before: String, private val after: String) :
    com.dimalab.storymodengine.client.editor.history.EditorCommand {

    override val icon: String get() = "objects"

    override fun undo() = EditorSceneState.restore(before)

    override fun redo() = EditorSceneState.restore(after)
}
